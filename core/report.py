"""
Generates the final month-end Bank Reconciliation Statement as a
formatted Excel workbook: Summary, Matched, Unmatched (Bank Book),
Unmatched (Bank Statement), and Flagged-for-Review sheets.
"""
import io
from datetime import date
import openpyxl
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter

HEADER_FILL = PatternFill(start_color="1F4E78", end_color="1F4E78", fill_type="solid")
HEADER_FONT = Font(color="FFFFFF", bold=True)
FLAG_FILL = PatternFill(start_color="FFF2CC", end_color="FFF2CC", fill_type="solid")
MISMATCH_FILL = PatternFill(start_color="FCE4E4", end_color="FCE4E4", fill_type="solid")
THIN = Side(style="thin", color="CCCCCC")
BORDER = Border(left=THIN, right=THIN, top=THIN, bottom=THIN)
TITLE_FONT = Font(bold=True, size=14)
SUBTITLE_FONT = Font(italic=True, size=10, color="666666")


def _style_header(ws, row, ncols):
    for c in range(1, ncols + 1):
        cell = ws.cell(row=row, column=c)
        cell.fill = HEADER_FILL
        cell.font = HEADER_FONT
        cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
        cell.border = BORDER


def _autofit(ws, widths):
    for i, w in enumerate(widths, start=1):
        ws.column_dimensions[get_column_letter(i)].width = w


def _fmt_money(cell):
    cell.number_format = '#,##0.00'


def build_report(bankbook_entries, statement_entries, results,
                  bb_summary, st_summary, period_label,
                  account_no="", account_title="", recon_statement=None):
    wb = openpyxl.Workbook()

    # ---------------------------------------------------------- Summary ---
    ws = wb.active
    ws.title = "Summary"
    ws["A1"] = "PTV Employees Contributory Pension Fund"
    ws["A1"].font = TITLE_FONT
    ws["A2"] = "Bank Reconciliation Statement"
    ws["A2"].font = Font(bold=True, size=12)
    ws["A3"] = f"Period: {period_label}"
    ws["A3"].font = SUBTITLE_FONT
    if account_no:
        ws["A4"] = f"Account: {account_no}  {account_title}"
        ws["A4"].font = SUBTITLE_FONT

    matched = [r for r in results if r.match_type in ("cheque_no", "amount_date", "cheque_no_fuzzy")]
    unmatched_bb = [r for r in results if r.match_type == "unmatched_bankbook"]
    unmatched_st = [r for r in results if r.match_type == "unmatched_statement"]
    high_conf = [r for r in matched if r.confidence == "high"]
    med_conf = [r for r in matched if r.confidence == "medium"]

    rows = [
        ("", ""),
        ("Bank Book — as per company records", ""),
        ("  Opening Balance", bb_summary.get("opening_balance")),
        ("  Total Receipts", bb_summary.get("receipts_during_month")),
        ("  Total Payments", bb_summary.get("payments_during_month")),
        ("  Closing Balance", bb_summary.get("closing_balance")),
        ("", ""),
        ("Bank Statement — as per HBL", ""),
        ("  Opening Balance", st_summary.get("opening_balance")),
        ("  Total Debited", st_summary.get("total_debited")),
        ("  Total Credited", st_summary.get("total_credited")),
        ("  Closing Balance", st_summary.get("closing_balance")),
        ("", ""),
        ("Reconciliation Result", ""),
        ("  Bank Book entries", len(bankbook_entries)),
        ("  Bank Statement entries", len([e for e in statement_entries if e.direction != 'opening'])),
        ("  Matched (high confidence)", len(high_conf)),
        ("  Matched (needs verification)", len(med_conf)),
        ("  Unmatched — in Bank Book only", len(unmatched_bb)),
        ("  Unmatched — in Bank Statement only", len(unmatched_st)),
    ]
    r0 = 6
    for i, (label, val) in enumerate(rows):
        row = r0 + i
        ws.cell(row=row, column=1, value=label)
        c2 = ws.cell(row=row, column=2, value=val)
        if isinstance(val, (int, float)) and label.strip().lower().startswith(
                ("opening", "total", "closing")):
            _fmt_money(c2)
        if label and not label.startswith("  "):
            ws.cell(row=row, column=1).font = Font(bold=True)
    _autofit(ws, [38, 18])

    # ------------------------------------------- Reconciliation Statement --
    if recon_statement is not None:
        rs = recon_statement
        ws_rs = wb.create_sheet("Reconciliation Statement")
        ws_rs["A1"] = "Bank Reconciliation Statement"
        ws_rs["A1"].font = TITLE_FONT
        ws_rs["A2"] = f"Period: {period_label}"
        ws_rs["A2"].font = SUBTITLE_FONT

        row = 4
        brs_rows = [
            ("Balance as per Bank Book (Closing)", rs.bank_book_closing, True),
            ("Less: Unpresented Cheques (issued, not yet cleared by bank)",
             -rs.total_unpresented_cheques if rs.total_unpresented_cheques else 0, False),
            ("Add: Deposits in Transit (recorded, not yet credited by bank)",
             rs.total_deposits_in_transit, False),
            ("Add: Bank-side debits not yet recorded in Bank Book",
             rs.total_bank_only_debits, False),
            ("Less: Bank-side credits not yet recorded in Bank Book",
             -rs.total_bank_only_credits if rs.total_bank_only_credits else 0, False),
            ("= Adjusted Balance", rs.adjusted_balance, True),
            ("Balance as per Bank Statement (Closing)", rs.bank_statement_closing, True),
            ("Unexplained Difference (should be ~0)", rs.unexplained_difference, True),
        ]
        for label, val, bold in brs_rows:
            ws_rs.cell(row=row, column=1, value=label).font = Font(bold=bold)
            c = ws_rs.cell(row=row, column=2, value=val)
            _fmt_money(c)
            if bold:
                c.font = Font(bold=True)
            row += 1

        def _write_item_table(ws, start_row, title, items, total):
            ws.cell(row=start_row, column=1, value=title).font = Font(bold=True, size=12)
            hdr_row = start_row + 1
            headers = ["Date", "Cheque/Ref No", "Name", "Amount", "Note"]
            for c, h in enumerate(headers, start=1):
                ws.cell(row=hdr_row, column=c, value=h)
            _style_header(ws, hdr_row, len(headers))
            r = hdr_row + 1
            for item in items:
                ws.cell(row=r, column=1, value=item.date)
                ws.cell(row=r, column=2, value=item.reference)
                ws.cell(row=r, column=3, value=item.name)
                cell = ws.cell(row=r, column=4, value=item.amount)
                _fmt_money(cell)
                ws.cell(row=r, column=5, value=item.note)
                for c in range(1, len(headers) + 1):
                    ws.cell(row=r, column=c).border = BORDER
                    if item.note:
                        ws.cell(row=r, column=c).fill = FLAG_FILL
                r += 1
            total_cell_label = ws.cell(row=r, column=3, value="TOTAL")
            total_cell_label.font = Font(bold=True)
            total_cell = ws.cell(row=r, column=4, value=total)
            total_cell.font = Font(bold=True)
            _fmt_money(total_cell)
            return r + 3

        row += 2
        row = _write_item_table(ws_rs, row, "Unpresented Cheques (issued, not yet cleared)",
                                 rs.unpresented_cheques, rs.total_unpresented_cheques)
        row = _write_item_table(ws_rs, row, "Deposits in Transit (recorded, not yet credited)",
                                 rs.deposits_in_transit, rs.total_deposits_in_transit)
        row = _write_item_table(ws_rs, row, "Bank-side debits not in Bank Book "
                                             "(e.g. prior-period cheques clearing now)",
                                 rs.bank_only_debits, rs.total_bank_only_debits)
        row = _write_item_table(ws_rs, row, "Bank-side credits not in Bank Book",
                                 rs.bank_only_credits, rs.total_bank_only_credits)
        _autofit(ws_rs, [52, 18, 26, 16, 34])

    # ---------------------------------------------------------- Matched ---
    ws2 = wb.create_sheet("Matched")
    headers = ["Date (Bank Book)", "Vr No", "Cheque/Ref No", "Direction",
               "Amount (Bank Book)", "Date (Statement)", "Amount (Statement)",
               "Match Basis", "Confidence", "Note"]
    ws2.append(headers)
    _style_header(ws2, 1, len(headers))
    for r in matched:
        be = bankbook_entries[r.bankbook_idx] if r.bankbook_idx is not None else None
        se = statement_entries[r.statement_idx] if r.statement_idx is not None else None
        row = [
            be.date if be else None, be.vr_no if be else None,
            be.cheque_no or (se.ref_no if se else None),
            be.direction if be else None,
            be.amount if be else None,
            se.date if se else None, se.amount if se else None,
            r.match_type, r.confidence, r.reason,
        ]
        ws2.append(row)
        cell_row = ws2.max_row
        _fmt_money(ws2.cell(row=cell_row, column=5))
        _fmt_money(ws2.cell(row=cell_row, column=7))
        if r.confidence == "medium":
            for c in range(1, len(headers) + 1):
                ws2.cell(row=cell_row, column=c).fill = FLAG_FILL
        for c in range(1, len(headers) + 1):
            ws2.cell(row=cell_row, column=c).border = BORDER
    _autofit(ws2, [14, 12, 14, 10, 16, 14, 16, 14, 12, 34])
    ws2.freeze_panes = "A2"

    # ------------------------------------------------ Unmatched Bank Book --
    ws3 = wb.create_sheet("Unmatched - Bank Book")
    headers3 = ["Date", "Vr No", "Cheque No", "Direction", "Amount", "Particulars", "Note"]
    ws3.append(headers3)
    _style_header(ws3, 1, len(headers3))
    for r in unmatched_bb:
        be = bankbook_entries[r.bankbook_idx]
        ws3.append([be.date, be.vr_no, be.cheque_no, be.direction, be.amount,
                    be.particulars[:120], r.reason])
        cell_row = ws3.max_row
        _fmt_money(ws3.cell(row=cell_row, column=5))
        for c in range(1, len(headers3) + 1):
            ws3.cell(row=cell_row, column=c).border = BORDER
            if be.flagged:
                ws3.cell(row=cell_row, column=c).fill = MISMATCH_FILL
    _autofit(ws3, [12, 12, 14, 10, 16, 55, 30])
    ws3.freeze_panes = "A2"

    # ----------------------------------------------- Unmatched Statement ---
    ws4 = wb.create_sheet("Unmatched - Bank Statement")
    headers4 = ["Date", "Type", "Ref/Cheque No", "Direction", "Amount", "Name", "Note"]
    ws4.append(headers4)
    _style_header(ws4, 1, len(headers4))
    for r in unmatched_st:
        se = statement_entries[r.statement_idx]
        ws4.append([se.date, se.txn_type, se.ref_no, se.direction, se.amount,
                    se.name, r.reason])
        cell_row = ws4.max_row
        _fmt_money(ws4.cell(row=cell_row, column=5))
        for c in range(1, len(headers4) + 1):
            ws4.cell(row=cell_row, column=c).border = BORDER
            if se.flagged:
                ws4.cell(row=cell_row, column=c).fill = MISMATCH_FILL
    _autofit(ws4, [12, 18, 14, 10, 16, 30, 30])
    ws4.freeze_panes = "A2"

    # ------------------------------------------------------- Flagged tab ---
    ws5 = wb.create_sheet("Flagged for Review")
    headers5 = ["Source", "Date", "Reference", "Amount", "Direction", "Reason", "Original OCR Line"]
    ws5.append(headers5)
    _style_header(ws5, 1, len(headers5))
    for be in bankbook_entries:
        if be.flagged:
            ws5.append(["Bank Book", be.date, be.cheque_no or be.vr_no, be.amount,
                        be.direction, be.flag_reason, be.source_line[:200]])
            for c in range(1, len(headers5) + 1):
                ws5.cell(row=ws5.max_row, column=c).border = BORDER
    for se in statement_entries:
        if se.flagged:
            ws5.append(["Bank Statement", se.date, se.ref_no, se.amount,
                        se.direction, se.flag_reason, se.source_line[:200]])
            for c in range(1, len(headers5) + 1):
                ws5.cell(row=ws5.max_row, column=c).border = BORDER
    _autofit(ws5, [16, 12, 14, 16, 10, 30, 60])
    ws5.freeze_panes = "A2"

    buf = io.BytesIO()
    wb.save(buf)
    buf.seek(0)
    return buf

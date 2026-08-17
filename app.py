import io
import sys
import os
import pandas as pd
import streamlit as st

sys.path.insert(0, os.path.dirname(__file__))
from core.ocr_engine import pdf_to_page_texts, check_tesseract
from core.bankbook_parser import parse_bank_book
from core.statement_parser import parse_bank_statement
from core.matcher import reconcile
from core.report import build_report
from core.reconciliation_statement import build_reconciliation_statement

st.set_page_config(page_title="PTV CPF Bank Reconciliation", page_icon="🏦", layout="wide")

# --------------------------------------------------------------------------
# Styling
# --------------------------------------------------------------------------
st.markdown("""
<style>
    .block-container { padding-top: 1.5rem; max-width: 1200px; }
    #MainMenu, footer { visibility: hidden; }

    .ptv-hero {
        background: linear-gradient(135deg, #0b3d66 0%, #14588f 55%, #1b7a9e 100%);
        border-radius: 16px;
        padding: 2rem 2.2rem;
        color: #ffffff;
        margin-bottom: 1.6rem;
        box-shadow: 0 8px 24px rgba(11, 61, 102, 0.25);
    }
    .ptv-hero h1 {
        font-size: 1.9rem;
        font-weight: 800;
        margin: 0 0 .2rem 0;
        color: #ffffff;
        letter-spacing: -.02em;
    }
    .ptv-hero h2 {
        font-size: 1.05rem;
        font-weight: 500;
        margin: 0 0 .6rem 0;
        color: #cfe8f7;
    }
    .ptv-hero p {
        margin: 0;
        color: #d9edf7;
        font-size: .92rem;
        max-width: 780px;
        line-height: 1.5;
    }
    .ptv-badge {
        display: inline-block;
        background: rgba(255,255,255,.14);
        border: 1px solid rgba(255,255,255,.25);
        border-radius: 999px;
        padding: .2rem .75rem;
        font-size: .78rem;
        font-weight: 600;
        color: #eaf6ff;
        margin-bottom: .9rem;
        letter-spacing: .02em;
    }

    div[data-testid="stMetric"] {
        background: #f7f9fc;
        border: 1px solid #e6ebf2;
        border-radius: 12px;
        padding: .9rem 1rem .7rem 1rem;
    }
    div[data-testid="stMetricLabel"] { font-size: .82rem; color: #55647a; }
    div[data-testid="stMetricValue"] { font-size: 1.6rem; color: #0b3d66; font-weight: 700; }

    h2, h3 { color: #0b3d66; }

    .ptv-footer {
        margin-top: 2.5rem;
        padding-top: 1rem;
        border-top: 1px solid #e6ebf2;
        color: #8a94a6;
        font-size: .8rem;
        text-align: center;
    }
</style>
""", unsafe_allow_html=True)

st.markdown("""
<div class="ptv-hero">
    <span class="ptv-badge">🏦 PTV EMPLOYEES CONTRIBUTORY PENSION FUND</span>
    <h1>Bank Reconciliation System</h1>
    <h2>Automated OCR-powered reconciliation for scanned Bank Book &amp; HBL Bank Statement</h2>
    <p>Upload the scanned Bank Book and HBL Bank Statement for a month — the system reads both
    with OCR, matches every transaction primarily by cheque number (falling back to amount + date
    for lump-sum transfers), and produces a full Bank Reconciliation Statement with an itemised
    Unpresented Cheques list — plus a downloadable Excel report.</p>
</div>
""", unsafe_allow_html=True)

# --------------------------------------------------------------------------
# Tesseract check
# --------------------------------------------------------------------------
# Tesseract is a server-side dependency. On Streamlit Community Cloud it is
# installed by packages.txt; the user should not have to select a Windows
# executable path from the browser.
tess_ok, tess_error = check_tesseract()
if not tess_ok:
    st.error(
        "**Tesseract OCR isn't reachable on the server — scanning is disabled.**\n\n"
        f"Error: `{tess_error}`\n\n"
        "If this app is deployed on Streamlit Community Cloud, make sure the "
        "project root contains `packages.txt` with `tesseract-ocr` and "
        "`tesseract-ocr-eng`, then redeploy/reboot the app. No Tesseract path "
        "needs to be selected in the frontend."
    )
    st.stop()

if "results" not in st.session_state:
    st.session_state.results = None

with st.sidebar:
    st.header("1. Upload files")
    bb_file = st.file_uploader("Bank Book (PDF)", type=["pdf"], key="bb_file")
    st_file = st.file_uploader("Bank Statement (PDF)", type=["pdf"], key="st_file")
    period_label = st.text_input("Period label (for report header)", placeholder="e.g. August 2025")
    account_no = st.text_input("Account No. (optional)", placeholder="CD-5886-03")
    run_btn = st.button("🚀 Run Reconciliation", type="primary", width='stretch',
                         disabled=not (bb_file and st_file))
    st.divider()
    st.caption("OCR takes roughly 1–3 minutes depending on the number of pages. "
               "Please don't close this tab while it runs.")

def _ocr_with_progress(pdf_bytes, label):
    prog = st.progress(0, text=f"OCR-ing {label}...")
    def cb(cur, total):
        prog.progress(cur / total, text=f"OCR-ing {label}: page {cur}/{total}")
    pages, errors = pdf_to_page_texts(pdf_bytes, progress_cb=cb)
    prog.empty()
    empty_pages = sum(1 for p in pages if len(p.strip()) < 20)
    if empty_pages:
        st.warning(f"⚠️ {label}: {empty_pages} of {len(pages)} page(s) returned little or no "
                   f"text from OCR — those pages' entries will be missing. This usually means "
                   f"a low-quality/blurry scan for that specific page.")
    if errors:
        with st.expander(f"{label}: OCR errors on {len(errors)} page(s) (click to see details)"):
            for pg, err in errors:
                st.text(f"Page {pg}: {err}")
    return pages

if run_btn and bb_file and st_file:
    with st.spinner("Processing... this can take a couple of minutes for scanned PDFs."):
        bb_pages = _ocr_with_progress(bb_file.read(), "Bank Book")
        st_pages = _ocr_with_progress(st_file.read(), "Bank Statement")

        bb_entries, bb_period, bb_summary = parse_bank_book(bb_pages)
        st_entries, st_period, st_summary = parse_bank_statement(st_pages)
        results = reconcile(bb_entries, st_entries)

        if len(bb_entries) == 0 or len(st_entries) == 0:
            st.error("No entries could be parsed from one or both PDFs — OCR likely returned "
                     "empty text for every page. Check the warnings above. Common causes: "
                     "Tesseract language data missing, or the PDF pages are unreadably blurry.")

        st.session_state.results = dict(
            bb_entries=bb_entries, st_entries=st_entries, results=results,
            bb_summary=bb_summary, st_summary=st_summary,
            bb_period=bb_period, st_period=st_period,
            period_label=period_label or (bb_period[0].strftime("%B %Y") if bb_period[0] else ""),
            account_no=account_no,
        )
    st.success("✅ Reconciliation complete — review below.")

state = st.session_state.results
if state is None:
    st.info("👈 Upload both PDFs in the sidebar and click **Run Reconciliation** to begin.")
    st.markdown("""
    <div class="ptv-footer">Built for PTV Employees Contributory Pension Fund · OCR-powered bank reconciliation</div>
    """, unsafe_allow_html=True)
    st.stop()

bb_entries = state["bb_entries"]
st_entries = state["st_entries"]
results = state["results"]
bb_summary = state["bb_summary"]
st_summary = state["st_summary"]

matched = [r for r in results if r.match_type in ("cheque_no", "amount_date", "cheque_no_fuzzy")]
unmatched_bb = [r for r in results if r.match_type == "unmatched_bankbook"]
unmatched_st = [r for r in results if r.match_type == "unmatched_statement"]
high_conf = [r for r in matched if r.confidence == "high"]
med_conf = [r for r in matched if r.confidence == "medium"]
flagged_bb = [e for e in bb_entries if e.flagged]
flagged_st = [e for e in st_entries if e.flagged]

st.header("2. Summary")
c1, c2, c3, c4, c5 = st.columns(5)
c1.metric("Bank Book entries", len(bb_entries))
c2.metric("Statement entries", len([e for e in st_entries if e.direction != "opening"]))
c3.metric("Matched (high confidence)", len(high_conf))
c4.metric("Needs verification", len(med_conf))
c5.metric("Unmatched total", len(unmatched_bb) + len(unmatched_st))

bc1, bc2 = st.columns(2)
with bc1:
    st.markdown("**Bank Book (company records)**")
    st.dataframe(pd.DataFrame({
        "Metric": ["Opening Balance", "Receipts During Month", "Payments During Month", "Closing Balance"],
        "Amount": [bb_summary.get("opening_balance"), bb_summary.get("receipts_during_month"),
                   bb_summary.get("payments_during_month"), bb_summary.get("closing_balance")],
    }), width='stretch', hide_index=True)
with bc2:
    st.markdown("**Bank Statement (HBL)**")
    st.dataframe(pd.DataFrame({
        "Metric": ["Opening Balance", "Total Debited", "Total Credited", "Closing Balance"],
        "Amount": [st_summary.get("opening_balance"), st_summary.get("total_debited"),
                   st_summary.get("total_credited"), st_summary.get("closing_balance")],
    }), width='stretch', hide_index=True)

st.header("3. Reconciliation Statement")
st.caption("This walks from the Bank Book balance to the Bank Statement balance, showing exactly "
           "which cheques/entries are causing the difference and how much each contributes.")

rs = build_reconciliation_statement(bb_entries, st_entries, results, bb_summary, st_summary)

brs_rows = [
    ("Balance as per Bank Book (Closing)", rs.bank_book_closing),
    ("Less: Unpresented Cheques (issued, not yet cleared by bank)", -rs.total_unpresented_cheques),
    ("Add: Deposits in Transit (recorded, not yet credited by bank)", rs.total_deposits_in_transit),
    ("Add: Bank-side debits not yet recorded in Bank Book", rs.total_bank_only_debits),
    ("Less: Bank-side credits not yet recorded in Bank Book", -rs.total_bank_only_credits),
    ("= Adjusted Balance", rs.adjusted_balance),
    ("Balance as per Bank Statement (Closing)", rs.bank_statement_closing),
]
st.dataframe(pd.DataFrame(brs_rows, columns=["", "Amount"]), width='stretch', hide_index=True)

diff = rs.unexplained_difference
if diff is not None:
    if abs(diff) < 5:
        st.success(f"Fully reconciled — unexplained difference is Rs. {diff:,.2f} (rounding only).")
    else:
        st.warning(f"Unexplained difference: **Rs. {diff:,.2f}** — likely from the entries in the "
                   f"'Flagged for manual review' tab below where OCR couldn't read the amount/date "
                   f"confidently. Please verify those against the original scans.")

st.subheader("Unpresented Cheques")
st.caption("Cheques recorded as paid in the Bank Book this month but not yet cleared by the bank — "
           "these explain most of the balance difference.")
up_rows = [{"Date": i.date, "Cheque No": i.reference, "Amount": i.amount, "Note": i.note}
           for i in rs.unpresented_cheques]
up_df = pd.DataFrame(up_rows)
st.dataframe(up_df, width='stretch', height=300)
st.markdown(f"**Total Unpresented Cheques: Rs. {rs.total_unpresented_cheques:,.2f}** "
            f"({len(rs.unpresented_cheques)} cheques)")

with st.expander(f"Deposits in Transit ({len(rs.deposits_in_transit)}) — "
                  f"Rs. {rs.total_deposits_in_transit:,.2f}"):
    st.dataframe(pd.DataFrame([{"Date": i.date, "Ref No": i.reference, "Amount": i.amount, "Note": i.note}
                                for i in rs.deposits_in_transit]), width='stretch')

with st.expander(f"Bank-side entries not in Bank Book — Debits ({len(rs.bank_only_debits)}) "
                  f"Rs. {rs.total_bank_only_debits:,.2f} / Credits ({len(rs.bank_only_credits)}) "
                  f"Rs. {rs.total_bank_only_credits:,.2f}"):
    st.markdown("**Debits** (often prior-month cheques that cleared this month)")
    st.dataframe(pd.DataFrame([{"Date": i.date, "Ref No": i.reference, "Name": i.name, "Amount": i.amount}
                                for i in rs.bank_only_debits]), width='stretch')
    st.markdown("**Credits**")
    st.dataframe(pd.DataFrame([{"Date": i.date, "Ref No": i.reference, "Name": i.name, "Amount": i.amount}
                                for i in rs.bank_only_credits]), width='stretch')

st.header("4. Review")
tab1, tab2, tab3, tab4 = st.tabs([
    f"✅ Matched ({len(matched)})",
    f"❓ Unmatched — Bank Book ({len(unmatched_bb)})",
    f"❓ Unmatched — Statement ({len(unmatched_st)})",
    f"⚠️ Flagged for manual review ({len(flagged_bb) + len(flagged_st)})",
])

with tab1:
    rows = []
    for r in matched:
        be = bb_entries[r.bankbook_idx] if r.bankbook_idx is not None else None
        se = st_entries[r.statement_idx] if r.statement_idx is not None else None
        rows.append({
            "Date (Bank Book)": be.date if be else None,
            "Vr No": be.vr_no if be else None,
            "Cheque/Ref No": (be.cheque_no if be else None) or (se.ref_no if se else None),
            "Direction": be.direction if be else None,
            "Amount (Bank Book)": be.amount if be else None,
            "Date (Statement)": se.date if se else None,
            "Amount (Statement)": se.amount if se else None,
            "Match Basis": r.match_type,
            "Confidence": r.confidence,
            "Note": r.reason,
        })
    df = pd.DataFrame(rows)
    st.dataframe(df, width='stretch', height=420)

with tab2:
    rows = []
    for r in unmatched_bb:
        be = bb_entries[r.bankbook_idx]
        rows.append({
            "Date": be.date, "Vr No": be.vr_no, "Cheque No": be.cheque_no,
            "Direction": be.direction, "Amount": be.amount,
            "Particulars": be.particulars[:100], "Note": r.reason,
        })
    st.dataframe(pd.DataFrame(rows), width='stretch', height=420)
    st.caption("Typically: cheques issued this month but not yet cleared by the bank "
               "(outstanding cheques), or OCR couldn't read the amount clearly — check the "
               "Flagged tab for those.")

with tab3:
    rows = []
    for r in unmatched_st:
        se = st_entries[r.statement_idx]
        rows.append({
            "Date": se.date, "Type": se.txn_type, "Ref/Cheque No": se.ref_no,
            "Direction": se.direction, "Amount": se.amount,
            "Name": se.name, "Note": r.reason,
        })
    st.dataframe(pd.DataFrame(rows), width='stretch', height=420)
    st.caption("Typically: cheques issued in a prior month that cleared this month, or bank "
               "charges/adjustments with no bank-book counterpart.")

with tab4:
    st.markdown("These entries had unreadable or inconsistent data in the scan and were "
                "**not** used for automatic matching. Please verify against the original PDF.")
    rows = []
    for be in flagged_bb:
        rows.append({"Source": "Bank Book", "Date": be.date, "Reference": be.cheque_no or be.vr_no,
                      "Amount": be.amount, "Direction": be.direction, "Reason": be.flag_reason,
                      "OCR line": be.source_line[:150]})
    for se in flagged_st:
        rows.append({"Source": "Bank Statement", "Date": se.date, "Reference": se.ref_no,
                      "Amount": se.amount, "Direction": se.direction, "Reason": se.flag_reason,
                      "OCR line": se.source_line[:150]})
    st.dataframe(pd.DataFrame(rows), width='stretch', height=420)

st.header("5. Download report")
buf = build_report(bb_entries, st_entries, results, bb_summary, st_summary,
                    state["period_label"], account_no=state["account_no"], recon_statement=rs)
fname = f"PTV_CPF_Reconciliation_{state['period_label'].replace(' ', '_') or 'report'}.xlsx"
st.download_button("📥 Download Excel Reconciliation Report", data=buf, file_name=fname,
                    mime="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    type="primary")

st.markdown("""
<div class="ptv-footer">Built for PTV Employees Contributory Pension Fund · OCR-powered bank reconciliation</div>
""", unsafe_allow_html=True)

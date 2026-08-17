# PTV CPF Bank Reconciliation System

Ek Streamlit web app jo PTV Employees Contributory Pension Fund ke **Bank Book**
(company ledger) aur **HBL Bank Statement** ke scanned PDFs se OCR ke zariye
data nikal ke, cheque number / amount+date se match kar ke, monthly bank
reconciliation Excel report banati hai — Unpresented Cheques ki poori itemized
list ke saath.

## Kaise chalayen

### Windows (sabse aasan)
1. Pehli baar: [Tesseract OCR](https://github.com/UB-Mannheim/tesseract/wiki)
   install karein (default location pe, koi extra setting nahi chahiye).
2. `run_app.bat` pe **double-click** karein — dependencies khud install
   ho jayengi aur browser mein app khul jayega.

### Manual (Windows/Mac/Linux)
```bash
pip install -r requirements.txt --break-system-packages
# System mein Tesseract OCR install hona chahiye:
#   Ubuntu/Debian: sudo apt install tesseract-ocr
#   Mac: brew install tesseract
#   Windows: https://github.com/UB-Mannheim/tesseract/wiki se installer

streamlit run app.py
```

Browser mein `http://localhost:8501` khul jayega. Agar Tesseract kisi custom
location pe installed hai, app ke sidebar mein **⚙️ Settings → Tesseract OCR
path** mein full path paste kar dein — code change karne ki zaroorat nahi.


### Streamlit Community Cloud deployment

This project includes a `packages.txt` file so Streamlit Community Cloud installs
Tesseract OCR on the **server** automatically. The browser does not need access to
`C:\\Program Files\\Tesseract-OCR\\tesseract.exe`, and no Tesseract path should be
selected from the frontend.

`packages.txt` contains:
```text
tesseract-ocr
tesseract-ocr-eng
```

After pushing these files to GitHub, use **Reboot app** (or redeploy) so the Linux
system packages are installed. The code automatically detects `/usr/bin/tesseract`
and the Debian/Ubuntu `tessdata` directory.

## Use kaise karein

1. Sidebar mein **Bank Book PDF** aur **Bank Statement PDF** upload karein (ek
   mahine ka).
2. Period label likhein (e.g. "August 2025") — ye sirf report ke header mein
   dikhta hai.
3. **Run Reconciliation** click karein. Scanned PDFs pe OCR chalti hai
   (1-3 minute lag sakte hain, page count ke hisaab se).
4. Result screen pe:
   - **Summary**: Bank Book vs Bank Statement ke opening/closing balances
   - **Reconciliation Statement**: Bank Book balance se Bank Statement balance
     tak ka poora walk-through — kitne Unpresented Cheques hain (jo issue
     ho chuke lekin bank ne clear nahi kiye), unki poori list amount ke
     saath, aur total kitna farq create kar rahe hain. Deposits in Transit
     aur bank-side-only entries bhi alag se dikhti hain.
   - **Matched**: jo entries cheque number ya amount+date se match ho gayin
   - **Unmatched - Bank Book**: entries jo bank statement mein nahi milin
     (aksar: outstanding cheques jo abhi clear nahi huye)
   - **Unmatched - Statement**: entries jo bank book mein nahi milin
     (aksar: pichle mahine ke cheques jis mahine clear huye)
   - **Flagged for review**: jahan OCR poori tarah confident nahi (checkmark
     stamps, scan noise waghera ki wajah se) — original PDF se verify karein
5. **Download Excel Reconciliation Report** se poori report .xlsx mein mil
   jayegi (6 sheets: Summary, Reconciliation Statement, Matched,
   Unmatched-BankBook, Unmatched-Statement, Flagged for Review).

## System kaise kaam karta hai

### 1. OCR (`core/ocr_engine.py`)
- Pehle check karta hai ke PDF mein already text-layer hai ya nahi (fast path).
- Agar scanned/image-only PDF hai, Tesseract OCR chalati hai (300/200 DPI).
- Kuch malformed scanned pages `get_pixmap()` se blank render hote hain — us
  case mein system automatically embedded image ko directly nikal ke OCR
  karta hai.

### 2. Parsing (`core/bankbook_parser.py`, `core/statement_parser.py`)
- **Bank Book**: har "CPF Loan Paid" row se Date, Vr No, Cheque No, Amount
  nikalta hai. Multi-line "BEING AMOUNT RECEIVED / FUND TRANSFER" blocks
  (bulk transfers, in mein cheque number nahi hota) bhi handle karta hai.
- **Bank Statement**: HBL statement ki har row se Date, transaction type,
  reference/cheque no, aur amount nikalta hai. Direction (credit/debit)
  ka determination raw column figure + txn-type/counterparty-name heuristic
  se hota hai (kyunke scanned statement ka rightmost BALANCE column
  checkmark stamps ki wajah se sab se zyada noisy hota hai).
- OCR-specific noise (jaise "CHQ" ko "CHO" padhna, comma ke baad stray space,
  missing decimal points) ke liye tolerant regex/cleanup logic hai.

### 3. Matching (`core/matcher.py`)
- **Primary**: cheque/reference number ka exact match.
- **Fallback 1**: jin entries mein cheque number nahi hota (bulk fund
  transfers), unko amount + date (±3 din window) se match karta hai.
- **Fallback 2**: agar cheque number sirf 1 digit off ho (OCR misread) AUR
  amount bhi tight tolerance mein match kare, tab hi match karta hai.
- Jaan-boojh kar **amount-akela** (bina cheque/date confirmation ke) matching
  nahi karta — is se koi asal unpresented cheque galti se "matched" na dikhe.
  Financial reconciliation mein safe/conservative rehna zaroori hai.
- Har match ko confidence level milta hai: `high` (amount bhi match) ya
  `medium` (matched but verify karne layak).

### 4. Reconciliation Statement (`core/reconciliation_statement.py`)
- Bank Book closing balance se shuru ho kar, Unpresented Cheques ghata ke,
  Deposits in Transit jama kar ke, Bank Statement closing balance tak
  pohanchne ki koshish karta hai — bilkul standard BRS format ki tarah.
- Har unpresented cheque (date, cheque no, amount) individually list hoti
  hai, total ke saath — taake pata chale exactly konse cheques balance
  difference create kar rahe hain aur kitna.
- Jo residual "unexplained difference" bachta hai wo mostly un entries se
  aata hai jo scan noise ki wajah se flag hui hain (Flagged for Review
  tab dekhein).

### 5. Report (`core/report.py`)
- Formatted Excel workbook banata hai openpyxl se, 6 sheets ke sath.

## Limitations / Manual review kab zaroori hai

Scanned/photocopied bank documents pe OCR kabhi 100% accurate nahi hoti —
khaas kar jahan bank ke checkmark stamps numbers ke upar overlap karte hain,
ya scan ki resolution kam ho. System aise cases ko automatically **flag**
kar deta hai (Flagged for Review tab/sheet) taake accountant sirf un thodi
entries ko manually check kare, baqi sab automatic ho jaye. Different
computers ke Tesseract version thoda different OCR result de sakte hain —
agar numbers expected se thode alag lagen, Flagged tab aur Unmatched tabs
zaroor check karein.

## Files

```
app.py                        - Streamlit UI
run_app.bat                   - Windows one-click launcher
core/ocr_engine.py            - PDF -> OCR text (auto Tesseract-detect + blank-page fallback)
core/money_utils.py           - Shared OCR-noise-tolerant amount parsing
core/bankbook_parser.py       - Bank Book text -> structured entries
core/statement_parser.py      - Bank Statement text -> structured entries
core/matcher.py                - Reconciliation matching engine
core/reconciliation_statement.py - Formal BRS / Unpresented Cheques computation
core/report.py                 - Excel report generator
requirements.txt
```

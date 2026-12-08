# FundBridge

A startup investment (equity crowdfunding) platform where founders raise money from many small investors, and AI acts as an independent analyst for every investor.

WIX1002 Fundamentals of Programming · FOP Hackathon 2026 · Track 8: Fintech & Personal Finance · Team: Generic Team Name

> FundBridge is a student project and does not handle real money. All money is demo money.

## How to run

**Requirement:** Java JDK 17 or newer (`java -version` to check).

1. Open a terminal in this folder.
2. Start it:
   - macOS / Linux: `./run.sh`
   - Windows: double-click `run.bat`
   - Or by hand: `javac --release 17 -encoding UTF-8 -d out src/*.java` then `java -cp out Main`
3. Open **http://localhost:8080** in a browser. (If port 8080 is busy, the program prints the port it used.)
4. Stop it with **Ctrl+C** in the terminal.

On the very first run (no `data/users.txt`), FundBridge creates demo accounts and campaigns. After that, everything is loaded from the `data/` folder, so all changes survive a restart. Delete the `data/` folder to start again from the demo.

### AI features (optional)

The AI features call the ILMU API. To turn them on:

1. Copy `config.example.txt` to `config.txt`.
2. Paste your ILMU API key after `API_KEY=`.

Without a key (or without internet) every AI panel shows *"AI analysis is unavailable right now. You can still view the details and continue."* and everything else keeps working. `config.txt` is never committed.

### Demo accounts

| Username | Password | Role |
|---|---|---|
| `admin` | `admin123` | Admin |
| `aisha`, `ben`, `cara`, `dev` | `demo123` | Founders |
| `ishmam` | `demo123` | Retail investor (income $24,000, limit $2,400 per 12 months) |
| `lina` | `demo123` | Retail investor (income $60,000) |
| `pro` | `demo123` | Professional investor (no investment limits) |

Demo campaigns: **C001** Kopi Kita (FUNDED equity, with cap table), **C002** GreenCart (LIVE equity), **C003** MediMate (LIVE SAFE), **C004** SunRoof (LIVE revenue share), **C005** CoinTutor (PENDING, full of red flags for the admin review), **C006** a half-filled draft.

## What each role can do

- **Investor:** browse live campaigns (search, sector filter), read the AI due diligence report and ask the AI questions, invest (Java calculates whole shares or SAFE scenarios; AI explains the deal), cancel while more than 2 days remain, wallet (available, held in escrow, invested, retail limit, holdings, history, demo deposits, wallet report), report a campaign.
- **Founder:** browse campaigns read-only; My campaigns: 5-step listing application with errors shown above each field, AI Pitch Coach, submit with the founder declaration, launch once approved, close early, withdraw, record monthly revenue for revenue share campaigns.
- **Admin:** review queue with automatic flags, past rejections, AI Review Assistant and the 7-item checklist (Approve locked until all are ticked), reject with reason, pause / resume / remove campaigns, verification badges, suspend users, investor reports, advance the platform date to process deadlines, platform report.

## How it is built

**Java does all the processing; the web page only shows data and sends clicks.** Java's built-in `HttpServer` serves the pages in `web/` and answers every `/api/...` request by calling the managers.

Traced example: **Invest button** → `app.js` sends `/api/invest` → `Server.handle()` → `ApiHandler` → `InvestmentManager.invest()` (all limit checks) → `WalletManager.take()` → `FileManager.saveAll()` → JSON reply → the page shows the result and the updated wallet.

| Area | Classes |
|---|---|
| Users (inheritance) | `User` (abstract) → `Founder`, `Admin`, `Investor` (abstract) → `RetailInvestor`, `ProfessionalInvestor` |
| Campaigns (polymorphism) | `Campaign` (abstract) → `EquityCampaign`, `SAFECampaign`, `RevenueShareCampaign`, each overriding `calculateUnits`, `calculateCost`, `describeTerms`, `describeHolding` |
| Records | `Investment`, `Agreement`, `Wallet`, `Transaction`, `Rejection`, `CampaignReport` |
| Managers | `UserManager`, `CampaignManager`, `InvestmentManager`, `WalletManager` (plain arrays with an `int` counter, no Collections) |
| Rules | `ListingValidator` (form checks, consistency flags, red-flag phrases), `PlatformClock`, `LegalTexts` |
| Files | `FileManager` (all `.txt` files), `ReportGenerator` (`reports/`), `DemoData` |
| AI | `AIHelper` (the only class that calls the API), `AIFeatures` (Pitch Coach, Review Assistant, Due Diligence, Explain This Deal, Ask the AI), `AIResult`, `AITest` (test program) |
| Web | `Server`, `ApiHandler`, `Json`, `Params`, `FieldErrors`; `web/index.html`, `web/style.css`, `web/app.js` |
| Custom exceptions | `InvalidInputException`, `AuthenticationException`, `InvestmentLimitException`, `CampaignStateException`, `InsufficientFundsException`, `AIServiceException` |

Every error dialog on the page names the exception that was caught (e.g. `InvestmentLimitException caught`).

### Data files (`data/`)

One record per line, fields separated by `|`, lists inside a field use `;` and `~`, empty fields are saved as `-`. Typed text has `|`, `;`, `~` and new lines removed before saving.

`users.txt` · `agreements.txt` · `campaigns.txt` · `investments.txt` · `wallets.txt` · `transactions.txt` · `rejections.txt` · `flags.txt` (investor reports) · `system.txt` (platform date). AI replies are logged to `ai_log.txt`; due diligence reports are cached in `ai/`. Reports are written to `reports/`.

### Test the AI

`AITest` runs every AI feature on the demo campaigns against the real API and checks the reply format:

```
javac --release 17 -encoding UTF-8 -d out src/*.java && java -cp out AITest
```

## Team

| Name | Matric No. |
|---|---|
| MD Ishmam Bahar Chowdhury (leader) | 25089967 |
| Ibrahim Razzan Rajaka | 22097762 |
| Brian Ernest Nugroho | 25096114 |
| Muhammad Rafiqi Razieq | 25098403 |

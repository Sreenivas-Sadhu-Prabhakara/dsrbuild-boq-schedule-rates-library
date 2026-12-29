# DSRbuild — BOQ on Schedule-of-Rates Library

Part of **[Open MSME](https://sreenivas-sadhu-prabhakara.github.io/openmsme/)** — free, offline tools for
micro and small businesses in India and the Philippines.

Keep your CPWD DSR or state PWD Schedule of Rates as a searchable library, build a bill of quantities from
it, apply your project's cost-index factor and GST, and print a priced abstract of cost and an analysis of
rates. Runs on your own machine; nothing leaves it.

## What it does

- **Rate library** — one entry per Schedule-of-Rates item: code, description, the unit the rate is per, the
  rate (rupees and paise), its GST rate and HSN/SAC, and where it came from. An item's rate can be typed
  directly or **built up from an analysis of rates** (coefficients × basic rates of materials, labour and
  machinery, plus a contractor's profit-and-overheads percentage).
- **Estimates (BOQ)** — add library items with quantities. Each line is priced; the estimate's cost-index
  factor is applied, then GST is charged on the indexed (taxable) amount. Totals are always recomputed from
  the current library, never stored.
- **Exports** — a printable abstract of cost with a GST summary by rate, and a per-item analysis of rates;
  both also download as CSV.

All money is held in integer **paise** and rounded **half-up**; quantities to three decimals. No binary
floats touch currency.

## Who it's for

Estimators and small contractors in India preparing a BOQ against CPWD DSR or a state PWD Schedule of Rates.

## The named rules it implements

The tool hard-codes no rates. It implements the structure (how the cost index and GST apply) and keeps every
figure editable with a source. GST figures reflect the rationalisation of 22 September 2025.

| Rule | In this tool | Source (checked) |
|------|--------------|------------------|
| GST on works contracts, SAC 9954 (main & sub-contractor) | 18% (old 12% branch withdrawn, from 22 Sep 2025) | Notification 15/2025-CT(Rate) — accounts.iith.ac.in/pdf/GST/15-2025-CTR-eng1758171762.pdf; busy.in/sac-code-9954 (2026) |
| GST on cement (HSN 2523), iron & steel incl. TMT bars | 18% (cement was 28%) | taxaj.com/learn/gst-rate-on-cement-and-steel (2026) |
| GST main slabs since 22 Sep 2025 | nil / 5% / 18%, 40% on specified goods; 12% & 28% withdrawn for most supplies; goods-exemption list now Notn 10/2025 | taxguru.in GST-exemption-list-updated (2026-09); simpletaxindia.net (2026-12) |
| GST on bricks, tiles, sand | **not settled** — sources conflict; entered by the user as a custom rate with its own source | law_check (Open MSME, 22 Dec 2026): unresolved |
| CPWD DSR edition in force; GST embedding in DSR rates | **not confirmed from CPWD** — the library is the user's own | law_check (Open MSME, 22 Dec 2026): unresolved |
| Cost index | per-estimate, user-set (100% = Schedule base); applied to the amount, GST on the indexed value | user-set; "check current rules" |
| Contractor's profit & overheads in rate analysis | user-set percentage, labelled "check current rules" | user-set |

The tool offers nil / 5% / 18% / 40% as GST quick picks and **never defaults to 12% or 28%**. If a listed
item still carries one of those on your date of supply, enter it as a custom rate and record the notification.

## Install and run

Java 21 or later and Maven. No Spring, no runtime dependencies (JUnit is test-scope only).

```sh
mvn -q package
java -jar target/dsrbuild-boq-schedule-rates-library.jar
# then open http://127.0.0.1:8080/

# a different port or data file
java -jar target/dsrbuild-boq-schedule-rates-library.jar -addr 127.0.0.1:8306 -data ~/dsr.json

# tests
mvn -q test
```

Data is one JSON file (path shown in the interface). Writes are atomic with owner-only permissions; a damaged
file is refused rather than read as empty; a refused change is rolled back. Back up by copying the file.

## Scope and accuracy (what it does NOT do)

- It is an **estimating aid, not a Schedule of Rates and not a government form.** The abstract and analysis
  layouts are **this tool's own working layouts** — check them against the prescribed form before filing or
  tendering.
- It **ships no rates.** The published schedules are thousands of specific, dated figures; a guessed copy
  would be tendered as real. You enter them, record their source, and confirm each. An estimate using any
  unconfirmed rate — or a cost-index premium with no source — is stamped **DRAFT** until confirmed.
- It knows only what you type: a rate or quantity entered wrongly stays wrong. It does not fetch or validate
  any schedule, does not file or submit anything, does not compute security deposit, labour cess or statutory
  deductions, and makes **no claim that an estimate is approved, compliant or accepted.**
- Your rates and estimates are commercially sensitive and **stay on your machine** — no account, telemetry,
  update check, third-party script or outbound connection of any kind.

MIT licensed.

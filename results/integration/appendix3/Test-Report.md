# Holiday Booking Software Test Report

**Version 0.1 · 24 November 2026 · Evidence review**  
**Build under test** Git base `1785ae5`, with the working-tree sources and the local backend JAR identified in the build record. [Build provenance](build-provenance.json)

**Companion documents** Requirements Specification v2.0, Object-Oriented Design v1.1 and Test Plan v0.2. [Project test plan](../../../docs/testing/测试计划.md)

| Responsibility | Evidenced work | Contributor and hours |
| --- | --- | --- |
| Identity and frontend | Role, session, frontend contract and browser execution records | Team to confirm |
| Inventory and bookings | Quote, concurrency, pricing, cancellation and amendment evidence | Team to confirm |
| Payment and mail | WireMock callback and recovery logs, DirectMail delivery and inbox confirmation | Team to confirm |
| Deployment, data and reporting | Performance workload, SQL recovery, case register and reconciliation | Team to confirm |

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-11-24 | Consolidated available P1–P6 evidence and recorded acceptance gaps |

## 1. Test summary

### 1.1 Purpose, scope and system

The system supports resort availability search, reservation, customer membership, cancellation and rebooking, staff inventory operations, administrator governance, and personal and notification mail. Testing covers local business logic, real MySQL, live application APIs and browser views, the WireMock payment sandbox, and two live DirectMail messages. The deployment environment, actual financial settlement and production-scale dependencies are assessed only where evidence exists.

### 1.2 Objectives

| ID | Quality objective from the OOD | Evidence of success |
| --- | --- | --- |
| T1 | Correctness and privacy | Concurrent booking, original-owner and role boundaries, exact monetary balances, one debit/refund |
| T2 | Recoverability | Confirmed gateway states, delayed callbacks, retry and refund with stable identifiers, recovery of persisted data |
| T3 | Maintainability and portability | Repeatable tests, packaged runtime and configuration checks, portable migration and backup evidence |
| T4 | Performance | Search and own-booking list each meet p95 ≤ 2 s and zero 5xx under the specified resource and data profile |
| T5 | Usability | Portal isolation, accessible controls, clear feedback and full keyboard/zoom/browser journey checks |

## 2. Test environment

| Component | Tested configuration | Purpose and constraints |
| --- | --- | --- |
| Runtime | Windows 11, Java 21.0.8, Spring Boot 4.1.1, Node 24.22.1, Vue 3 | Java/JUnit with Maven Surefire/Failsafe, Vue with Vitest and Playwright/Edge |
| MySQL | Docker MySQL 8.4.13, Flyway V1–V6, independently namespaced schemas | Earlier P2 used disposable Testcontainers. The P6 TCP option grants generated temporary schemas to isolated test users. The P5 benchmark and restore use separate synthetic schemas. |
| Payment | WireMock 3.13.2, local wallet, signed callbacks | No public IP or money transfer. Alipay and Wechat are simulated method labels. |
| Email | Aliyun DirectMail SMTP over TLS for two P3 messages. Synthetic sender and deterministic doubles for the other cases. | SMTP acceptance and owner-confirmed receipt are separate evidence. Loss, retry, quota and ambiguity are simulated for controlled coverage. |
| Data and credentials | Separate roles, synthetic `.test` fixtures, separate real-receipt allowlist, Git-ignored credentials | Production data, public network latency and real settlement timing are outside the measured scope. The performance fixture uses 50 synthetic users and no outbound jobs. |

[Execution environment and build](build-provenance.json) · [P3 system data](../../system/p3/README.md) · [P5 workload](../../non-functional/performance/local/baseline/performance.json)

## 3. Test strategy

| Level | Method | Example of a worked test |
| --- | --- | --- |
| Unit | Equivalence classes, numeric boundaries, fixed clocks and test doubles | Two nights at 100.05 with a 0.90 ratio are each rounded to 90.05, for a total of 180.10 (`SH-001`). |
| API and integration | Decision table for role, ownership and session, with real MySQL constraints underneath | A staff user may filter bookings but is refused when changing prices (`ID-005`). Two customers competing for the last room yield at most one successful booking (`BO-001`). |
| System | Trace the customer, staff and administrator through the live service | A paid booking is confirmed once, an amendment or refund updates the correct original record, and a real booking confirmation reaches the designated inbox (`SYS-02`, `SYS-03`, `SYS-05`). |
| Failure injection | State transitions and error guessing around uncertain outcomes | A completed debit remains in MySQL during a missing callback. Delayed acknowledgement and replay finish in `SENT` with exactly one debit (`F02-01`, `F02-02`). |
| Non-functional | HTTP boundary probes, workload measurement and independent SQL restore | 50 preauthenticated sessions exercise both read APIs for 300 seconds. An exported fixture is restored into a new schema and checked for migration and data equivalence. |

The exit criteria are listed in section 8. The test register lists initial expectations, observed outcomes, final status, source artifact and evidence baseline for each included case.

## 4. Test execution results

### 4.1 Master summary and 4.2 module results

The generated summary reconciles the level, module and evidence-baseline views against the same register. Registered cases equal passed plus failed plus blocked. Executed cases equal passed plus failed. Successful retests replace the current status of the same case. Initial failures remain visible in the defect log and original reports. The tables label historical P1/P2 artifacts separately from current-workspace regression.

[Master summary and module totals](execution-summary.md) · [Machine-readable totals](execution-totals.json)

### 4.3 Test case register and key observations

| Case | Expected | Actual |
| --- | --- | --- |
| SYS-02 | Wrong PIN and foreign account leave the booking and funds protected. Verified success creates one debit. | Wrong/old PIN denied, unrelated customer received 404, two paid reservations confirmed under the two simulated method labels. |
| F01-03 | A slow authorisation does not debit or confirm. | HTTP 503 in 4.085 s. Order stayed pending and wallet debit count was zero. |
| F02-02 | A recovered callback and repeated authorisation result in a single debit. | Callback completed on attempt 3 with `SENT`, one debit and one confirmed booking. |
| F04-02 | Database stop fails the catalog request and restart preserves the existing booking and wallet. | HTTP 500 during interruption. Booking 13, the recorded 1,652.00 balance and room-type IDs matched after recovery. |
| F04-03 | A new Java process serves the previously committed booking and wallet data. | Process start timestamp changed. Booking 13 remained successful, its callback remained `SENT` and the recorded debit count remained one. |
| NF-01-LOCAL | 50 sessions, 100 rooms, 10,000 bookings, 300 seconds. Both per-endpoint p95 values ≤ 2 s and no 5xx. | 14,953 HTTP 200 responses. Availability p95 160.206 ms, own bookings p95 94.867 ms. This direct local API run is distinct from the named deployment profile. |
| NF-03-RESTORE | Restore the fixture to a fresh schema and compare records, relationships and migration checksums. | Restored in 7.517 s. Data counts, sampled joins, foreign keys and Flyway checksums matched, with zero orphan bookings. |

[Full case register](case-register.csv) · [P3 live evidence](../../system/p3/README.md) · [P4 recovery evidence](../../failure-injection/p4/README.md) · [P5 non-functional evidence](../../non-functional/p5/README.md)

## 5. Defects

The defect register identifies the module, reproduction, impact, priority, corrective action and actual retest. Browser setup and Maven access restrictions are execution blockers. The repeated source of test defects was a readiness or response-boundary assumption in the harness. Readiness now includes the correct application state and outage probes inspect HTTP status independent of the body representation.

[Defect log and severity summary](defect-log.md)

## 6. Test coverage

### 6.1 Code coverage

JaCoCo 0.8.12 published verified HTML and XML after running 85 Surefire and 6 Failsafe cases, all with zero failures, errors or skips. Coverage uses the compiled Java application in this run. The earlier Maven plugin resolution failure remains in the evidence archive. [JaCoCo HTML](../../non-functional/coverage/history/p6-20261124/run-20261124-202850-740694/jacoco/index.html) · [JaCoCo XML](../../non-functional/coverage/history/p6-20261124/run-20261124-202850-740694/jacoco/jacoco.xml) · [Initial attempt](../../non-functional/coverage/history/p6-20261124/coverage-run.log)

| Package group | Lines | Branches |
| --- | ---: | ---: |
| Overall | 76.44% | 61.40% |
| Domain | 94.74% | 71.70% |
| Application | 87.29% | 67.75% |
| Payment infrastructure | 63.77% | 47.19% |
| Mail infrastructure | 95.12% | 73.73% |
| Notification infrastructure | 98.91% | 88.46% |
| Persistence repositories and stores | 91.95% | 75.64% |

Package groups use the JaCoCo XML package counters. The persistence row aggregates classes ending in `Repository` or `Store` in infrastructure packages, including nested classes. Requirement evidence tracks the corresponding assertions and outstanding scenarios. The plan has no numeric JaCoCo release threshold for this run. [Requirements evidence matrix](requirement-evidence.csv)

### 6.2 Known gaps and treatment

| Gap | Risk and treatment |
| --- | --- |
| NFR01 target hardware and the deployment edge | Local performance met both API targets. Repeat on the named 4-core/8-GB runtime, recording actual resource limits and entry path. |
| Deployment edge, HTTPS when public, endpoint exposure and clean receiver | The deployed booking and checkout smoke and all 11 entry checks passed. Verify the final image manifest, container-restart persistence and a separate receiving machine. Public TLS requires its own target. |
| Full UI usability | Edge role, payment and history views have been verified. The user confirmed basic browser use on the updated deployed build. Record the browser matrix, keyboard journey, focus, narrow viewport and 200% zoom separately. |
| Exact crash and upgrade windows | The worker lease and recovery paths have unit/integration and live outage evidence. Precisely killing the process after claim or commit, and upgrading seeded V1–V5 data to V6, remain separate checks. An independent-server restore is also distinct from the successful schema restore. |
| Real funds, real internet latency and provider feedback | WireMock covers the contract and state transitions. Actual settlement, production traffic latency and automatic DirectMail bounce/complaint ingestion are outside the tested contract. SMS and inbound mailbox synchronisation are outside project scope. |
| Repository/CD evidence and sign-off | Keep an immutable release reference, publish CI and coverage artifacts after verification, add the requested redacted sandbox screenshots, and obtain team approval. No formal penetration test or external security certification is claimed. |

## 7. Executed scenario checklist

| Area | Executed scenario | Case evidence |
| --- | --- | --- |
| Registration and identity | Case-normalised registration, invalid credentials, missing CSRF, role mismatch, logout and denied protected access | `ID-001`, `ID-003`, `ID-006`, `PORTAL-001`, `SYS-01` |
| Catalogue and inventory | Continuous room nights, occupied-room protection, overlapping maintenance and last-room concurrency | `CA-001`, `CA-002`, `BO-001`, `BO-004`, `SYS-04` |
| Booking and quote | Expired quote and changed idempotency payload, preservation of the original price and cancellation inventory release | `BO-003`, `BO-005`, `CH-001` |
| Cancellation and reschedule | Full customer refund, lower-priced amendment, additional payment and record versioning | `CH-002`, `CH-003`, `CH-004`, `SYS-03`, `F03-02` |
| Payments and wallet | Unauthenticated or stale signature, wrong PIN, insufficient balance, duplicate/uncertain handling and two sandbox labels | `WP-001`, `WP-004`, `SW-003`–`SW-006`, `SYS-02`, `F02-02` |
| Notifications and mail | D1/D3 scheduling, stale/expired reminders, ambiguous send, old lease and two external receipts | `NO-002`, `NO-003`, `NO-009`, `NO-010`, `SYS-05-INBOX` |
| Data and money | Per-night rounding, mismatched incoming amount, recorded recovery, file restore and orphan check | `SH-001`, `PA-006`, `F04-02`, `NF-03-RESTORE` |
| Ownership | Another customer cannot access a private booking or personal message | `BO-004`, `ML-002`, `SYS-02`, `SYS-05` |

## 8. Assessment and lessons

| Exit criterion | Assessment |
| --- | --- |
| Recorded automated and critical path checks pass | See the reconciled totals. The verified system evidence covers the six Edge checks and both DirectMail inbox receipts. |
| Major open defects | The scoped defect log records the initial errors and their retests. Final acceptance requires team triage and closure or agreed treatment of all remaining blockers. |
| Coverage evidence published | JaCoCo HTML and XML are available. Reviewed line and branch results are in section 6.1. |
| Required OOD failure modes and deployment checks | Java restart and deployed edge checks passed. Exact crash windows, initial live payment creation timeout, legacy upgrade and independent receiver remain pending. |
| Traceability and approval | All 27 requirements have traceable evidence or explicit gaps. Contributor details, final release linkage and approval remain pending. |

Start performance fixtures, negative paths and recovery early enough to measure them before delivery. Keep transport fixtures isolated from real email and financial side effects. Store per-run snapshots so an observed failure can be compared with its retest without conflating old and current builds.

| Deliverable | Status |
| --- | --- |
| Plan, register, execution logs, defect log and traceability | Available in this workspace |
| Sandbox evidence | Structured WireMock transaction logs and confirmed DirectMail receipts available. Redacted graphical screenshots remain pending. |
| JaCoCo HTML/XML | Available |
| Publication version and repository URL | Pending |
| Team lead, team members and assessor sign-off | Names, dates and signatures pending |

# Claims Pre-Check: AI-Assisted Healthcare Claim Adjudication

A Spring Boot + Spring AI project that uses a **graph workflow of multiple agents** to pre-check US healthcare insurance claims and route each one to **APPROVE**, **REJECT** or **MANUAL REVIEW**, with reasons.

> **How to use this file:** follow the steps in order and tick the checkboxes as you go.
> If we change an approach, add a step or skip one while building, **this README must be updated** (see [Change Log](#change-log)).

---

## 1. The Problem

When a patient visits a doctor, the provider sends a **claim** (a bill) to the insurance company. Before paying, the insurer must check it. Today much of this is slow and manual:

- **Many claims contain errors:** missing fields, invalid or mismatched codes, services the plan does not cover.
- **Rejected claims cost money:** fixing and resubmitting takes days or weeks, and provider payment is delayed.
- **Reviewers are overloaded:** staff read documents by hand and apply long policy rules, so they miss things and decide inconsistently.
- **Fraud is hard to spot:** duplicate billing, billing for services not given, billing a higher-priced code than was performed (upcoding).

## 2. What We Are Solving

An automated **pre-check** that reads a claim, finds errors and risks before payment, and decides:

| Decision | Meaning |
|---|---|
| `APPROVE` | Claim is clean, covered and low-risk |
| `REJECT` | Claim has a definite problem (invalid, not covered, duplicate) |
| `MANUAL_REVIEW` | Uncertain or risky; a human decides |

Every decision comes with **explainable reasons** from each agent, stored for audit.

## 3. Use Cases

1. **Clean claim:** Ravi has an active policy. Knee X-ray, consultation and a matching diagnosis. Result: `APPROVE`.
2. **Missing or invalid data:** the claim has no diagnosis code, or a CPT code that doesn't exist. Result: `REJECT` right at intake (the graph short-circuits).
3. **Not covered:** the policy expired before the service date, or the plan excludes the service. Result: `REJECT`.
4. **Needs prior authorization:** an MRI that the policy says requires prior auth, and none is on file. Result: `MANUAL_REVIEW` or `REJECT` with the reason.
5. **Duplicate billing:** the same patient, code and date was billed already. Result: `REJECT`.
6. **Suspicious provider (fraud signal):** a provider keeps billing the most expensive code (upcoding) or has a history of denials. Result: `MANUAL_REVIEW`.

## 4. How a US Healthcare Claim Works (Quick Primer)

1. Patient visits a provider and shows the insurance card.
2. Provider records the **diagnosis (ICD-10)** and the **services performed (CPT)**.
3. The billing team builds a claim (CMS-1500 for doctors, UB-04 for hospitals).
4. The claim is submitted electronically (EDI 837) through a clearinghouse.
5. **Adjudication (our project's area):** the insurer checks eligibility, coverage, medical necessity, duplicates, pricing, prior authorization.
6. Decision: **approved**, **denied** or **pended** (sent to a human).
7. Payment and an Explanation of Benefits (EOB) to the patient.
8. If denied, the provider fixes and resubmits, or appeals.

**Key terms:** ICD-10 (diagnosis code), CPT (procedure code), Eligibility (policy active on the service date), Adjudication (checking and deciding a claim), Prior authorization (advance approval for certain services).

> Scope note: we accept claims as **JSON**. Real EDI 837 parsing is out of scope.

---

## 5. Architecture

### Agents

| Agent | Job | Uses |
|---|---|---|
| Intake Validator | Required fields, formats, code validity | DB lookup |
| Eligibility Agent | Policy active? Service covered? | DB tools |
| Coding Agent | Do CPT and ICD-10 make sense together? | LLM + code tables |
| Policy Agent | Coverage and prior-auth rules | RAG (pgvector) |
| Fraud Agent | Duplicates, unusual amounts, provider history | DB + memory |
| Decision Agent | Combines findings into the final decision with reasons | LLM |

### Graph workflow

```mermaid
flowchart TD
    A[Submit claim] --> B[Intake Validator]
    B -- invalid --> R[REJECT]
    B -- valid --> C[Eligibility Agent]
    B -- valid --> D[Coding Agent]
    B -- valid --> E[Policy Agent]
    C --> F[Fraud Agent]
    D --> F
    E --> F
    F --> G[Decision Agent]
    G -- high risk or uncertain --> H[Human Review - pause]
    G -- clean --> P[APPROVE]
    G -- definite problem --> R
    H --> I[Resume with reviewer decision]
    I --> J[Save decision and memory]
    P --> J
    R --> J
```

Graph features used: **parallel branches**, **conditional edges**, **early exit**, **human-in-the-loop pause/resume**, **shared state**.

### Memory

- **Short term:** the graph state for one claim (findings from each agent).
- **Long term (Postgres):** past decisions and per-provider patterns. The Fraud Agent reads a provider's history.

### Data model (tables and entities)

Solid lines are real foreign keys. Dotted lines are **logical links only** (no FK on purpose, so an invalid claim can still be stored and rejected with a reason).

```mermaid
erDiagram
    MEMBER ||--o{ POLICY : "has"
    POLICY ||--o{ POLICY_COVERAGE : "defines rules"
    CLAIM ||--o{ CLAIM_LINE : "has"
    CLAIM ||--o{ CLAIM_DIAGNOSIS : "has"
    CLAIM ||--o| CLAIM_DECISION : "final decision"
    CLAIM ||--o{ AGENT_FINDING : "audit trail"

    MEMBER ||..o{ CLAIM : "member_id"
    POLICY ||..o{ CLAIM : "policy_number"
    PROVIDER ||..o{ CLAIM : "provider_id"
    PROVIDER ||..o| PROVIDER_HISTORY : "provider_id"
    CPT_CODE ||..o{ CLAIM_LINE : "cpt_code"
    CPT_CODE ||..o{ POLICY_COVERAGE : "cpt_code"
    ICD10_CODE ||..o{ CLAIM_DIAGNOSIS : "icd10_code"

    MEMBER { string id PK
        string full_name
        date date_of_birth }
    POLICY { string policy_number PK
        string member_id FK
        date start_date
        date end_date
        string status }
    POLICY_COVERAGE { long id PK
        string policy_number FK
        string cpt_code
        boolean covered
        boolean prior_auth_required }
    CLAIM { long id PK
        string member_id
        string policy_number
        string provider_id
        date service_date
        string status
        decimal total_billed }
    CLAIM_LINE { long id PK
        long claim_id FK
        string cpt_code
        int units
        decimal billed_amount }
    CLAIM_DIAGNOSIS { long claim_id FK
        string icd10_code }
    CLAIM_DECISION { long id PK
        long claim_id FK
        string decision
        int risk_score
        string summary }
    AGENT_FINDING { long id PK
        long claim_id FK
        string agent_name
        string status
        int risk_points
        string reasons }
    PROVIDER { string id PK
        string name
        string specialty }
    PROVIDER_HISTORY { string provider_id PK
        int total_claims
        int denied_claims
        decimal avg_billed_amount }
    CPT_CODE { string code PK
        string description
        decimal standard_amount }
    ICD10_CODE { string code PK
        string description }
```

| Table | Entity class (package `domain`) | Repository |
|---|---|---|
| `member` | `Member` | `MemberRepository` |
| `policy` | `Policy` | `PolicyRepository` |
| `policy_coverage` | `PolicyCoverage` | `PolicyCoverageRepository` |
| `claim`, `claim_line`, `claim_diagnosis` | `Claim` (owns `ClaimLine` list and diagnosis code list), `ClaimLine` | `ClaimRepository` |
| `claim_decision` | `ClaimDecision` | `ClaimDecisionRepository` |
| `agent_finding` | `AgentFinding` | `AgentFindingRepository` |
| `provider`, `provider_history` | `Provider`, `ProviderHistory` | `ProviderRepository`, `ProviderHistoryRepository` |
| `cpt_code`, `icd10_code` | `CptCode`, `Icd10Code` | `CptCodeRepository`, `Icd10CodeRepository` |

### Data flow: what each step reads and writes

*(Agents are built in Phase 4 and the graph in Phase 5. This shows the target flow.)*

```mermaid
flowchart LR
    API["POST /api/claims"] -->|writes SUBMITTED| CLAIM[(claim, claim_line, claim_diagnosis)]
    CLAIM --> INTAKE[Intake Validator]
    INTAKE -.reads.-> REF[(member, policy, provider, cpt_code, icd10_code)]
    CLAIM --> ELIG[Eligibility Agent]
    ELIG -.reads.-> COV[(policy, policy_coverage)]
    CLAIM --> CODING[Coding Agent]
    CODING -.reads.-> CODES[(cpt_code, icd10_code)]
    CLAIM --> POLICYAG[Policy Agent]
    POLICYAG -.RAG search.-> VEC[(vector_store, pgvector)]
    CLAIM --> FRAUD[Fraud Agent]
    FRAUD -.reads.-> HIST[(claim history, provider_history, cpt_code amounts)]
    INTAKE --> FIND[(agent_finding)]
    ELIG --> FIND
    CODING --> FIND
    POLICYAG --> FIND
    FRAUD --> FIND
    FIND --> DECIDE[Decision Agent]
    DECIDE -->|writes| DEC[(claim_decision)]
    DECIDE -->|updates status| CLAIM
    DECIDE -->|Phase 6 updates| HIST
```

**In words**
1. The API stores the claim (`claim`, `claim_line`, `claim_diagnosis`) with status `SUBMITTED`.
2. Each agent reads the claim plus its own reference data, and writes one row to `agent_finding` (status, risk points, reasons).
3. The Decision Agent reads all findings for the claim, writes `claim_decision`, and sets `claim.status` to `APPROVED`, `REJECTED` or `MANUAL_REVIEW`.
4. In Phase 6 the decision also updates `provider_history`, which the Fraud Agent reads on later claims. That is the long-term memory.

### Tech stack

Java 25, Spring Boot 4.2.0, Spring AI 2.1.0, `spring-ai-agent` 0.8.0 (experimental), OpenAI, Postgres 17 + pgvector, Flyway, JPA, Swagger UI.

---

## Current Status (Journey So Far)

*Last updated: 2026-12-20*

**Done**
- Phase 1 (foundation) and Phase 2 (domain and data) are built. Phase 2 verification is yours (step 2.5).
- Phase 3 (RAG knowledge base): 7 policy PDFs ingested (1,797 chunks, one embedding per table), retrieval tested on 10 questions.
- Phase 4 (agents): all six agents built by you with unit tests, in `agents/`: Intake Validator, Eligibility, Coding (LLM), Policy (RAG + LLM), Fraud, Decision (rules in code, LLM only writes the summary). Chat model: `gpt-5.4-mini`.
- Code is on GitHub.

**You are here:** Phase 5, the graph workflow. The straight path (Intake, parallel checks, Fraud, Decision) runs end to end; the conditional edges (5.4) are done; next is human review (5.5).

**Still open from earlier (not changed, your call)**
- `native-maven-plugin` and `spring-ai-vector-store-advisor` in the pom (see step 1.1).
- OpenAI key and pgvector settings needed for step 3.2a.

---

## 6. Step-by-Step Plan

Tick each box as you finish it.

### Phase 1: Foundation

- [~] **1.1** Clean `pom.xml`: remove `native-maven-plugin` and `spring-ai-vector-store-advisor` (pgvector starter already includes it).
- [x] **1.2** Add dependencies:
  - `spring-boot-starter-validation`
  - `spring-boot-starter-actuator`
  - `spring-boot-docker-compose` (optional)
  - `spring-boot-starter-flyway` and `flyway-database-postgresql`
  - `spring-ai-pdf-document-reader`
  - `springdoc-openapi-starter-webmvc-ui` (3.x line for Boot 4)
  - `spring-ai-starter-model-chat-memory-repository-jdbc` (verify the artifact name on start.spring.io)
  - Test scope: `spring-boot-testcontainers`, `testcontainers-postgresql` (optional)
  - Verify the Flyway and springdoc artifact names against Boot 4.2.
- [x] **1.3** Put `compose.yaml` in the project root (Postgres 17 with pgvector, **host port 5433**).
- [x] **1.4** Start the database (PowerShell):
  ```powershell
  docker compose up -d
  docker compose ps
  ```
- [x] **1.5** Create `application.yml`:
  ```yaml
  spring:
    datasource:
      url: jdbc:postgresql://localhost:5433/claims_db
      username: claims
      password: claims
    ai:
      openai:
        api-key: ${OPENAI_API_KEY}
      vectorstore:
        pgvector:
          initialize-schema: true
  ```
  Set the key in PowerShell before running:
  ```powershell
  $env:OPENAI_API_KEY = "your-key-here"
  ```
- [x] **1.6** Run the app once to confirm it starts and connects to the DB.

### Phase 2: Domain and data

- [x] **2.1** Flyway migrations in `src/main/resources/db/migration`:
  - `V1__init_schema.sql`: `member`, `policy`, `policy_coverage`, `cpt_code`, `icd10_code`, `provider`, `provider_history`, `claim`, `claim_diagnosis`, `claim_line`, `claim_decision`, `agent_finding`.
  - `V2__seed_data.sql`: sample data (see below).
- [x] **2.2** JPA entities (package `domain`) and repositories (package `repository`).
- [x] **2.3** Seed data (members, policies, codes, coverage rules, providers, provider history, one past claim).
- [x] **2.4** `POST /api/claims` (stores the claim as `SUBMITTED`) and `GET /api/claims/{id}`.
- [ ] **2.5** Run the app and verify (see "Verify Phase 2" below).

**Design notes**
- `claim` does **not** use foreign keys for member, policy, provider or codes. An invalid claim must still be stored so the Intake Validator can reject it with a reason.
- `policy_coverage` (added to the original table list) holds, per policy and CPT code, whether it is covered and whether prior authorization is required.
- `spring.jpa.hibernate.ddl-auto=validate`: Flyway owns the schema, Hibernate only checks it matches the entities.
- Diagnosis codes may be empty on submit on purpose (use case 2).

**Seed data (for testing the use cases)**

| Item | Value | Used for |
|---|---|---|
| Member `M1001` + policy `POL-5001` | Active 2026-01-01 to 2026-12-31 | clean claim (use case 1) |
| Member `M1002` + policy `POL-5002` | Expired 2025-12-31 | not eligible (use case 3) |
| `POL-5001` covers 73562, 99213, 99214, 99215, 80053 | covered | clean claim |
| `POL-5001` + CPT `73721` (knee MRI) | covered, **prior auth required** | use case 4 |
| `POL-5001` + CPT `27447` (knee replacement) | **not covered** | use case 3 |
| Past claim `1001` | M1001, PRV-200, 2026-11-05, CPT 73562 | duplicate check (use case 5) |
| Provider `PRV-200` | 120 claims, 6 denied, avg 110 | normal provider |
| Provider `PRV-300` | 80 claims, 40 denied, avg 450 | suspicious provider (use case 6) |
| CPT `99999`, ICD-10 `X00.0` | not in code tables | invalid codes (use case 2) |

**Verify Phase 2 (PowerShell)**
```powershell
./mvnw spring-boot:run
```
Check Flyway applied the migrations: the log should show `Successfully applied 2 migrations`. Then, in another window:
```powershell
$body = '{"memberId":"M1001","policyNumber":"POL-5001","providerId":"PRV-200","serviceDate":"2026-12-10","diagnosisCodes":["M25.561"],"lines":[{"cptCode":"73562","units":1,"billedAmount":120.00},{"cptCode":"99213","units":1,"billedAmount":90.00}]}'
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/claims -ContentType "application/json" -Body $body
Invoke-RestMethod -Uri http://localhost:8080/api/claims/1001
```
The POST should return `status: SUBMITTED` with an id of 2000 or higher. Also open `http://localhost:8080/swagger-ui.html`.

### Phase 3: Knowledge base (RAG)

- [x] **3.1** Policy documents written: 7 PDFs, **670 pages**, in `src/main/resources/policies/` (see list below).
- [x] **3.2** Ingestion (you build this, steps below).
- [x] **3.3** Retrieval test (you build this, questions below). First run: all 10 questions returned a correct answer in the top 5.

**The documents (fictional plan "Evergreen Health Plan", consistent with the seed data)**

| File | Pages | What it holds |
|---|---|---|
| `01_Evergreen_Gold_PPO_2026_Evidence_of_Coverage.pdf` | 19 | Gold PPO plan (POL-5001): eligibility, cost sharing, worked examples, exclusions, benefits by category, FAQ, glossary |
| `02_Evergreen_Silver_HMO_2025_Evidence_of_Coverage.pdf` | 6 | Silver HMO plan (POL-5002), which **ended 2025-12-31** |
| `03_Procedure_Coverage_Guide_2026.pdf` | 351 | One entry per procedure code (143 codes): background, indications, coverage, prior auth, limits, documentation, bundling, related codes, denials, FAQ |
| `04_Prior_Authorization_Guide_2026.pdf` | 87 | PA process and timeframes, per-category criteria, one entry per code that needs PA or is excluded (evidence, decisions, timeline) |
| `05_Medical_Necessity_Guidelines_2026.pdf` | 108 | One entry per diagnosis (ICD-10): supported procedures, red flags, pathway, coding pitfalls, example claim reviews |
| `06_Billing_and_Claims_Adjudication_Rules_2026.pdf` | 63 | Claim rules, 27 modifiers (checklists, payment examples), 32 denial reason codes (root causes, workflow) |
| `07_Fraud_Waste_Abuse_and_Provider_Monitoring_2026.pdf` | 36 | Risk scoring, provider tiers, legal background, fraud schemes (detection, investigation), case studies |

Facts in the documents that match the database seed: `73721` (knee MRI) needs prior auth; `27447` (knee replacement) is excluded under POL-5001; POL-5002 expired 2025-12-31; PRV-300 is a high-risk provider (50% denial rate); duplicate and timely filing (180 days) rules.

Note: the text is generated from structured data and templates, so many pages share the same structure. That is useful for learning, because retrieval has to tell similar pages apart by their specific codes.

**How chunking and retrieval work (the idea)**
1. **Read:** a document reader turns the PDF into `Document` objects (text plus metadata such as file name and page number). `PagePdfDocumentReader` gives one `Document` per page.
2. **Split (chunk):** a splitter cuts each `Document` into smaller pieces. Chunks must be small enough to embed well and big enough to keep meaning. `TokenTextSplitter` cuts by token count and keeps metadata on every chunk.
3. **Embed:** the embedding model turns each chunk into a vector (a list of numbers that represents its meaning).
4. **Store:** `VectorStore.add(chunks)` saves the text, metadata and vector in the pgvector table.
5. **Retrieve:** at question time the question is embedded too, and the store returns the top-k chunks whose vectors are closest (`SearchRequest` with `topK`, `similarityThreshold` and an optional metadata filter).
6. **Augment:** the retrieved chunks are put in the prompt so the model answers from them (`QuestionAnswerAdvisor` does steps 5 and 6 for a `ChatClient`).

**Step 3.2: what you build (suggested order)**
- [x] **3.2a** Config in `application.yaml`: set the embedding model to `text-embedding-3-small`, and pgvector `dimensions: 1536` and `initialize-schema: true`. Set `OPENAI_API_KEY`.
- [x] **3.2b** Create `PolicyIngestionService`. Load the PDFs from `classpath:policies/*.pdf` (a `ResourcePatternResolver` can list them).
- [x] **3.2c** Read each PDF with `PagePdfDocumentReader`. Add metadata to every `Document`: file name, document type, page number.
- [x] **3.2d** Split with `TokenTextSplitter`. Start with the defaults, then try a smaller chunk size, and compare the number of chunks.
- [x] **3.2d-2** (added) Handle tables separately: find tables with tabula-java, remove the table text from the page text before splitting (`PageTextWithoutTables`), and store each table as ONE chunk (main heading + table heading or description + rows; not split into row groups). Format: two-column `Item | Detail` tables as `label: value` lines, other tables as a pipe table with the header once (saves about 20% tokens compared with repeating column names per row). Metadata: `content_type` = `table` or `text`, plus `cpt` / `icd10` taken from the main heading.
- [x] **3.2e** Add the chunks to the `VectorStore` in batches. Do not ingest again on every startup: check whether the table already has data first.
- [x] **3.2f** Count rows in the `vector_store` table and look at a few chunks and their metadata in the database.

**Step 3.3: retrieval test questions**
Add a small test endpoint or test class that calls `vectorStore.similaritySearch(...)` and prints the chunks. Try these and check the answer is in the top results:

| Question | Expected in the retrieved text |
|---|---|
| Does POL-5001 cover total knee replacement? | CPT 27447 excluded, CO-96, Joint Care rider |
| Does a knee MRI need prior authorization? What are the criteria? | Required; 6 weeks conservative care, plain films within 60 days |
| How long is a prior authorization valid? | 90 days |
| What is the timely filing limit? | 180 days |
| What happens to a claim dated after the policy ended? | CO-27, policy not active |
| How many therapy visits are covered per year? | 30 combined visits |
| What does reason code CO-18 mean? | Exact duplicate claim |
| When does a provider become high risk? | Denial rate above 40% (Tier 4) |
| When did the Silver HMO plan end? | December 31, 2025 |
| Diagnosis M17.11 with total knee replacement: what is the outcome? | Excluded under the plan |

**Results of the first run (topK = 5, 1,797 chunks: 666 table chunks + 1,131 text chunks)**

| # | Documents returned | Expected | Result |
|---|---|---|---|
| 1 | 03, 04 | 03, 04 (and 01) | OK |
| 2 | 04 | 04, 03 | OK |
| 3 | 04 | 04, 01 | OK |
| 4 | 06, 04 | 01, 06 | OK |
| 5 | 02, 01, 06 | 06, 01, 02 | OK |
| 6 | 03 | 01 | OK (file 03 also states the limit) |
| 7 | 06 | 06 | OK |
| 8 | 07 | 07 | OK |
| 9 | 02 | 02, 01 | OK |
| 10 | 05 | 05 (plus 03 or 04) | OK |

Note: file 03 has 143 near-identical per-code entries, so its repeated sentences can compete with the main source for general questions. A `doc_type` metadata filter is the first thing to try when that happens.

**Experiments to understand chunking and retrieval**
- Change the chunk size and re-run the questions: which setting gives the best results?
- Change `topK` (3, 5, 10) and the `similarityThreshold`: when do you get noise?
- Add a metadata filter (for example only `03_Procedure_Coverage_Guide`): how do the results change?
- Ask for a code that exists in many pages (for example `73562`) and see whether the right page wins.

### Phase 4: Agents

- [x] **4.1** Intake Validator (plain code, no LLM): required ids, service date (not in the future, within 180 days), valid ICD-10 and CPT codes (checked against the code tables), units > 0, billed amount >= 0. Unit test: `IntakeValidatorAgentTest`.
- [x] **4.2** Eligibility Agent (plain code, no LLM): member exists, policy exists and belongs to the member, policy active on the date of service. Unit test: `EligibilityAgentTest` (mocked repositories).
- [x] **4.3** Coding Agent (first LLM agent): `ChatClient` with a system prompt, CPT and ICD-10 descriptions from the DB, structured answer (`CodingResult`), WARN with 30 risk points on a mismatch, WARN if the LLM call fails. Model `gpt-5.4-mini` (`gpt-5-mini` was shut down). Live test: `CodingAgentLiveTest`.
- [x] **4.4** Policy Agent (RAG): per claim line, searches the policy documents (`PolicySearchService`, 6 chunks), the LLM answers excluded / prior authorization required with `[file, page]` sources. Excluded gives FAIL, prior authorization gives WARN (30 points), a failed review gives WARN. Live test: `PolicyAgentLiveTest`.
- [x] **4.5** Fraud Agent (plain code, no LLM): duplicate (same member, provider, date) gives FAIL; billed above 200% of standard 20 points; provider denial rate above 25% 20 or above 40% 35; provider average billed above 200% of standard 20. Unit test: `FraudAgentTest`.
- [x] **4.6** Decision Agent: plain code decides (any FAIL rejects; a WARN with 0 points means an unchecked review and goes to manual review; score 60 and above goes to manual review; score 30 to 59 with two or more warnings goes to manual review; otherwise approve), the LLM only writes the summary, with a fallback summary built from the reasons if the call fails. Returns `DecisionResult(decisionType, riskScore, summary)`. Unit test: `DecisionAgentTest` (mocked `ChatClient`). Changed from the original plan, where the LLM decided.
- [x] **4.7** Each agent returns a structured `Finding` object (agent name, status, reasons, risk points).

### Phase 5: Graph workflow

- [x] **5.1** Graph state: `ClaimState(claim, findings)` with `of(..)` and `withFinding(..)`; `ClaimOutcome(state, decision)` is the graph result.
- [x] **5.2** Nodes built with `AgentNodes.builder(..)` in `ClaimWorkflow`: intake, eligibility, coding, policy, fraud, decision; `buildGraph()` wires them with `Graph.sequence(..).then(..)`.
- [x] **5.3** Eligibility, Coding and Policy run in **parallel** with `AgentNodes.parallel(..)`, `SelectionPolicy.all()` and a `merge` combiner. Run with `GraphAgent`; live test `ClaimWorkflowLiveTest` passes.
- [x] **5.4** Conditional edges with `Graph.builder()`: if any finding is FAIL (after Intake or after the parallel checks), the graph goes straight to Decision (REJECT). Tests: `ClaimWorkflowLiveTest` (good claim, empty member id, unknown member).
- [ ] **5.5** Human review: pause the graph on MANUAL_REVIEW; resume with `POST /api/claims/{id}/review`.

### Phase 6: Memory

- [ ] **6.1** After each decision, update `provider_history` (claim count, denial count, average billed amount).
- [ ] **6.2** Fraud Agent reads that history to raise or lower risk.

### Phase 7: API and polish

- [ ] **7.1** `GET /api/claims/{id}` returns status, decision and every agent's findings (audit trail).
- [ ] **7.2** Swagger UI available at `/swagger-ui.html`.
- [ ] **7.3** Prepare 6 test claims, one per use case in section 3.
- [ ] **7.4** Basic tests: one per use case.
- [ ] **7.5** Update this README with the final run instructions and the sample requests.

Estimated effort: about 5 to 6 hours.

---

## 7. Sample Claim JSON (draft)

```json
{
  "memberId": "M1001",
  "policyNumber": "POL-5001",
  "providerId": "PRV-200",
  "serviceDate": "2026-12-10",
  "diagnosisCodes": ["M25.561"],
  "lines": [
    { "cptCode": "73562", "units": 1, "billedAmount": 120.00 },
    { "cptCode": "99213", "units": 1, "billedAmount": 90.00 }
  ]
}
```

*(The exact fields may change as we build. Update this if they do.)*

---

## 8. Viewing this README in IntelliJ IDEA

- IntelliJ already includes the **Markdown** plugin (bundled and on by default). Open `README.md` and use the editor and preview split toggle at the top right.
- To render the **Mermaid** diagram in the preview, install the **Mermaid** plugin: *Settings → Plugins → Marketplace → search "Mermaid"*. Restart the IDE after installing.

---

## 9. Decisions and Assumptions

- Claims are JSON, not EDI 837.
- Postgres runs on host port **5433** because 5432 is already used locally.
- `spring-ai-agent` is experimental (0.8.0), so its API can change. Pin the version.
- Codes (CPT, ICD-10) are a small seeded subset, not the full official sets.

## Change Log

Record every change to the plan here (date, what changed, why).

| Date | Change | Reason |
|---|---|---|
| 2026-12-18 | Initial plan created | Project start |
| 2026-12-18 | Postgres host port set to 5433 | 5432 already in use locally |
| 2026-12-18 | Step 3.1 done: 7 PDFs (509 pages) generated into src/main/resources/policies; Phase 3 expanded with chunking/retrieval explanation, sub-steps 3.2a to 3.2f, test questions and experiments | You want to build ingestion yourself and learn chunking and retrieval |
| 2026-12-19 | Step 3.2 completed (1,797 chunks stored) and 3.3 first run done: all 10 test questions returned a correct answer; added the results table | Retrieval check before building the agents |
| 2026-12-19 | 4.2 done: `EligibilityAgent` with unit tests | Second agent, plain DB checks |
| 2026-12-19 | 4.3 done: `CodingAgent` (LLM) and live test; chat model set to `gpt-5.4-mini` | `gpt-5-mini` returned 404 (shut down) |
| 2026-12-19 | 4.4 done: `PolicyAgent` (RAG + LLM) and live test | Reasons carry the source file and page |
| 2026-12-20 | 5.4 done: `buildGraph()` uses `Graph.builder()` with `conditionalEdge` after Intake and after the parallel checks | Any FAIL means REJECT in the Decision rules, so skipping the remaining nodes cannot change the result |
| 2026-12-20 | 5.1 to 5.3 done: `ClaimState`, `ClaimOutcome`, `ClaimWorkflow` with six nodes and a parallel checks node; straight-path graph runs in `ClaimWorkflowLiveTest` | The library is experimental (`spring-ai-agent`), so edges and nodes are typed; `Finding` now turns a null reasons list into an empty list |
| 2026-12-20 | 4.6 and 4.7 done: `DecisionAgent` (rules in code, LLM writes the summary) and `DecisionResult`; Phase 4 finished | The LLM does not decide, so decisions are repeatable and testable |
| 2026-12-20 | 4.5 done: `FraudAgent` with unit tests | Points taken from the risk table in the fraud policy document |
| 2026-12-19 | Phase 4 started: `Finding` record (agent, status, riskPoints, reasons) and the Intake Validator with all rules and unit tests | First agent, no LLM needed |
| 2026-12-19 | 3.2d-2 decisions: one embedding per whole table (largest tables are about 4,000 tokens, below the 8,191 limit), pipe-table format with the header once, `cpt` / `icd10` metadata on table chunks; fixed `withPunctuationMarks` to keep the default break characters | Avoid splitting tables and avoid repeating column names on every row |
| 2026-12-18 | Added step 3.2d-2: tables extracted with tabula-java (merged across pages, with main heading and table heading or description) and stored as separate chunks; text chunks exclude table text. Added experiment classes and Python script in `scripts/` | `TokenTextSplitter` was splitting tables in the middle and losing their headings |
| 2026-12-18 | Steps 3.2a (yaml: OpenAI embedding, pgvector HNSW/COSINE, 1536 dims) and 3.2b (file listing) done by you; noted that tables in the PDFs may need structure-aware chunking and metadata | Learning path: baseline first, then improve chunking |
| 2026-12-18 | PDFs rebuilt: sections now flow continuously (no forced page per section) with added content (clinical background, bundling, workflows, examples, FAQs); about 90% average page fill; total 670 pages | Earlier PDFs had large blank areas and did not look like real manuals |
| 2026-12-18 | Added data model ER diagram and data flow diagram to section 5 | Help understand how tables, entities and agents connect |
| 2026-12-18 | Phase 2 implemented: Flyway V1/V2, entities, repositories, claim API; added `policy_coverage` table; claim table has no FKs; added Flyway deps, removed duplicate webmvc dependency | Start of Phase 2 |
| 2026-12-18 | Project folder connected; added Current Status section; marked step 1.3 done and 1.2 mostly done | Sync README with the real project state |

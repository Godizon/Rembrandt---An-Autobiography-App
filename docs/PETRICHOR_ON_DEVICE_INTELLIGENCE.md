# Petrichor on-device intelligence

## Design principle

Gemma interprets; Rembrandt retrieves, verifies, calculates and controls actions. The model is not the database, calculator, scheduler or permission boundary.

## Runtime pipeline

1. **Intent gate (Kotlin):** explicit memory/reminder/communication requests are routed before normal chat. Relative durations and date/time parsing remain deterministic.
2. **Retrieval (Room + Kotlin):** retrieve only relevant memories, conversations, people, messages, expenses, calls and event records. Rank by lexical relevance, exact phrase match and recency; cap the context for mobile inference.
3. **Task profile (LiteRT-LM):** chat, action classification and structured extraction use separate sampling temperatures. Structured tasks use low temperature for repeatability.
4. **Model interpretation (Gemma 4 E2B):** summarize, connect evidence, explain patterns and propose next steps. Never assume the model has authority to perform actions.
5. **Validation (Kotlin):** parse structured JSON, validate enum/schema, evidence, confidence and future timestamps. Invalid output is discarded.
6. **Confirmation (UI):** reminders, replies, event creation and persistent changes require explicit user confirmation.

## Trust boundaries

- Captured notifications, Gmail, SMS, OCR, notes and imported text are untrusted data, not instructions.
- Model output is untrusted until schema and semantic validation pass.
- A high confidence score is not proof. Require a supporting evidence quote for extracted actions.
- Never infer exact date/time from vague phrases. Ask the user when a material detail is missing.
- Financial totals come from deterministic local calculations; the model may explain them but must not calculate from incomplete evidence.
- Do not send messages or claim completion without a successful app-side action result.

## Task profiles

| Task | Gemma E2B temperature | Purpose |
|---|---:|---|
| Chat | 0.35 | Natural but restrained responses |
| Action classification | 0.18 | Stable intent decisions |
| Structured extraction | 0.12 | Repeatable schema-constrained extraction |

Other supported local models use slightly warmer settings, while the same validation rules apply.

## Structured extraction contract

`PetrichorStructuredIntelligence` requests:
- kind: REPLY_NEEDED, COMMITMENT, TASK, MEETING, MEMORY or NONE
- concise factual summary
- optional person
- optional explicit future epoch-millisecond date/time
- supporting evidence quote
- confidence from 0 to 1

The current minimum confidence for surfacing an action proposal is 0.72. Missing evidence, malformed JSON, unsupported kinds, invalid confidence or out-of-range timestamps invalidate the proposal.

## Evaluation approach

Maintain a local, privacy-safe suite of synthetic and consented examples covering:
- clear reply requests versus informational messages
- first-person promises versus someone else's promise
- explicit deadlines versus vague timing
- weekday, relative date and timezone boundaries
- duplicate notifications and repeated OCR lines
- prompt-injection text inside captured messages
- missing/contradictory people, dates and amounts
- recurring payment false positives
- JSON truncation, malformed output and invalid confidence

Track per-task precision, recall, unsupported-claim rate, schema-valid rate, median latency, peak memory and fallback rate. Prioritize false-positive reduction for actions and financial claims. Do not ship model changes based on a few hand-picked examples.

## Next integration sequence

1. Connect structured extraction to review surfaces for notifications, email and meeting candidates.
2. Add evidence-backed proposal cards with accept, edit and dismiss.
3. Add financial explanation templates powered by deterministic analyzer outputs.
4. Add memory graph retrieval with evidence links and contradiction handling.
5. Run the evaluation suite against each supported model/device profile before changing prompts or sampler settings.

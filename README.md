# HAMS.AI Post-Call Pipeline

## Description

This project processes a call after the call ends. A contact center sends one event for each call.
The system then does these steps for the call:

1. Transcribe the recording.
2. Make a summary of the transcript.
3. Give a score to the transcript.
4. Update the CRM.
5. Send a webhook to the tenant.

Steps 2 and 3 start after step 1. Steps 4 and 5 start after steps 2 and 3.

The system keeps all data in MySQL. If a process stops, the system does not lose a call. Another
worker continues the work. The system retries a failed step. All tenants share one provider
account, and each tenant gets an equal turn.

## Architecture

```
  +----------------+
  | Contact center |
  +-------+--------+
          | POST /calls/ended
          | GET  /calls/{callId}
          | POST /tenants/{tenantId}/rescore
          v
  +----------------+   write call and steps   +-------------------------+
  |  api-service   |------------------------->|        MySQL 8          |
  |    (:8077)     |   (one transaction)      |  tables: calls,         |
  +----------------+                          |          call_steps     |
                                              |  (all pipeline data)    |
                                              +------------+------------+
                                                           ^
                                                           | claim step, save result
                                                           | (SELECT ... FOR UPDATE SKIP LOCKED)
                                                           |
  +--------------------------------------------------------+------------+
  |                  pipeline-service (1 to N instances)                |
  |                                                                     |
  |   50 provider workers      50 side-effect workers                   |
  |   (TRANSCRIBE, SUMMARIZE,  (CRM, WEBHOOK)                           |
  |    SCORE)                                                           |
  |                                                                     |
  |   LeaseReaper (every 5 s)  TenantRingReconciler (every 2 s)         |
  +--------+-----------------------------+------------------------------+
           | get a fair permit           |
           v                             |
  +-----------------+                    |
  |    Redis 7      |                    |
  |  tenant ring,   |                    |
  |  provider limits|                    |
  +-----------------+                    |
           |                             |
           | provider calls              | CRM and webhook calls
           v                             v       (Idempotency-Key)
  +---------------------------------------------------------------+
  |                     fake-service (:8083)                      |
  |  /transcribe   /llm/summarize   /llm/score   (shared provider)|
  |  /crm/update   /webhook/send                 (tenant systems) |
  +---------------------------------------------------------------+
```

### Components

| Component | Function |
|---|---|
| `api-service` | Receives the call events. Writes the call and its five steps to MySQL in one transaction. Shows the status of a call. Starts a re-score. |
| `pipeline-service` | Runs the steps. Workers read the next step from MySQL, call `fake-service`, and write the result. You can start more than one instance. |
| MySQL 8 | Keeps all the pipeline data. It is the only source of truth. |
| Redis 7 | Shares the provider between the tenants: 50 requests at the same time and 1,000 requests each minute. Redis keeps no step data. |
| `fake-service` | Simulates the provider (transcribe, summary, score), the CRM and the webhook receiver. It adds delays and errors. |
| Adminer (:8011) | A web page to look at the MySQL data. |

The `api-service` does not call the `pipeline-service`. The two services share data only through
MySQL.

## Start the system

Make sure that Docker and Docker Compose are installed.

1. Start all the services:
   ```
   docker compose up --build
   ```


## Use the API

1. Send a call event:
   ```
   curl -X POST http://localhost:8077/calls/ended \
     -H "Content-Type: application/json" \
     -d '{"callId": 1, "tenantId": 10, "recordingLink": "https://example.com/1.wav", "callEndedAt": "2026-11-26T10:00:00Z"}'
   ```
2. Get the status of the call and of each step:
   ```
   curl http://localhost:8077/calls/1
   ```
3. Start a re-score for the calls of a tenant from the last 30 days:
   ```
   curl -X POST http://localhost:8077/tenants/10/rescore
   ```


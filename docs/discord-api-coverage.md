# Discord API Coverage

Task 4 creates this minimal coverage file for webhook compatibility endpoints.
Task 6 expands this file into the full official resource family matrix.

| Resource family | Endpoint | Status | Notes |
| --- | --- | --- | --- |
| Webhooks | `POST /webhooks/{webhook.id}/{webhook.token}/slack` | Intentionally unsupported | Slack-compatible execution is not exposed as an MCP tool in Task 4 because the native webhook execution route covers Discord message payloads directly. |
| Webhooks | `POST /webhooks/{webhook.id}/{webhook.token}/github` | Intentionally unsupported | GitHub-compatible execution is not exposed as an MCP tool in Task 4 because agents should use the native webhook execution route with explicit Discord payloads. |

# 通信仕様書

# 0. 本書の位置づけ

本書は、[01_requirements.md](./01_requirements.md) の FR-005〜FR-008・NFR-006・NFR-008 と、[02_system_architecture.md](./02_system_architecture.md) 3章（通信層）・2.5節（Tick Synchronizer）で定めた方針を、Minecraft側（サーバー）とPython側（AI）が実装時にそのまま参照できる具体的なAPI仕様へ落とし込むものである。

| ID | 決定内容 | 本書での反映箇所 |
|---|---|---|
| D-004 | PoCはREST、MVPはWebSocket | 1章、7章 |
| D-005 | AI操作は抽象Action | 3章 |
| D-010 | Seed固定必須 | 4.3節 |
| Q-003 | tick同期＝同期リクエスト方式 | 6章 |
| Q-004 | AI推論はtick上限あり、超過時デフォルトActionへフォールバック | 6章 |
| FR-006〜FR-008 | Game State API / Action API / Match Control API | 2〜4章 |
| NFR-006 | AI応答タイムアウト時に試合を止めない | 6章 |
| NFR-008 | API・WebSocketはlocalhost限定 | 1章 |

本書はPoC（REST、Milestone 0〜1）とMVP（WebSocket、Milestone 2〜）の両方を対象とするが、現時点で確定しているのはREST版のみである。WebSocket版のメッセージ形式は7章に暫定案を示すが、**未確定**であり、Milestone 2着手時に本書を更新して確定させる。

---

# 1. 通信の基本方針

- 通信範囲は `localhost` に限定する。外部ネットワークからのアクセスは想定しない（NFR-008）
- PoCフェーズ（Milestone 0〜1）はHTTP RESTのみを用いる（D-004）
- MVPフェーズ（Milestone 2〜）でWebSocketへ移行し、tick境界通知に対してAIが応答するプッシュ型同期とする（D-004、[02_system_architecture.md](./02_system_architecture.md) 3.5節）
- APIバージョンはURLに含める。現行バージョンは `v1` とする
- リクエスト・レスポンスは特記なき限り `application/json` とする
- Minecraft内部のEntity表現を直接公開せず、本書で定義するDTOのみを境界として公開する（[02_system_architecture.md](./02_system_architecture.md) 3.4節、NFR-002）

## 1.1 ベースURL（PoC/MVP共通）

```text
http://127.0.0.1:25566
```

ポート25566はMilestone 0の技術検証で決定した（`minecraft-mod`側は起動オプション `-Daisoccer.port=<port>` で上書き可能。デフォルト25566）。

---

## 1.2 Milestone 0 PoC実装範囲（重要）

本章（2〜4章）はMVP以降を見据えたGameState/Action DTOのフルスペックを定義しているが、Milestone 0で実際に実装されているのはそのうち以下の**サブセットのみ**である。実装箇所は `minecraft-mod/src/main/java/com/aisoccer/mod/poc/` 配下（`PocHttpServer` / `TestEntityManager` / `ExternalApiNotifier`）。

- プレイヤーはサーバー起動時に自動生成される単一のテスト用Entity（Sheep）固定。`player_id` は `"test-entity"` のみ有効（他の値は `PLAYER_NOT_FOUND`）
- `GET /api/v1/match/state` は `tick` と `self`（`player_id` / `position` / `velocity` / `is_moving`）のみを返す。`match_state` / `score` / `teammates` / `opponents` / `ball` / `goals` は未実装（Milestone 1以降）
- `POST /api/v1/player/action` は `MOVE_TO`（`params.target=[x,z]`）と `STOP` のみ実装。`PASS` / `SHOOT` / `KICK` は `INVALID_ACTION`（400）を返す
- `GET /api/v1/health` （PoCで追加した簡易ヘルスチェック。`{"status":"ok","tick":<tick>}` を返す。2〜4章のDTO仕様には未反映）
- `POST /api/v1/match/start` / `reset` / `stop` は未実装（Milestone 1でMatchManagerと合わせて実装する）
- さらにMilestone 0では「Minecraftから外部APIへの通信」の技術検証として、`ExternalApiNotifier` がサーバー起動時・Action適用時に外部API（デフォルト `http://127.0.0.1:8765/events`、起動オプション `-Daisoccer.externalApiUrl=<url>` で上書き可）へ非同期でイベント通知（POST）を行う。これは2〜7章のDTO仕様には含まれない、Milestone 0限定の技術検証用の追加通信である

動作確認手順は[04_development_environment_setup.md](./04_development_environment_setup.md) 6章を参照。

---

# 2. 共通データ型（DTO）

## 2.1 座標・ベクトル

Position / Velocityはいずれも3要素配列 `[x, y, z]` とする（Minecraftのワールド座標系に準拠）。

```json
[12.3, 1.0, 8.5]
```

## 2.2 MatchState（試合状態）

[01_requirements.md](./01_requirements.md) FR-004の状態遷移に対応する列挙値。

```text
READY | KICKOFF | PLAYING | GOAL | HALFTIME | FULLTIME
```

## 2.3 GameState DTO

Game State APIのレスポンス本体。FR-006の必須項目をすべて含む。

| フィールド | 型 | 説明 |
|---|---|---|
| `tick` | integer | 現在のtick番号 |
| `match_state` | MatchState | 試合状態 |
| `score.home` | integer | ホームチーム得点 |
| `score.away` | integer | アウェイチーム得点 |
| `self` | PlayerState | リクエスト元AIが操作するプレイヤーの状態 |
| `teammates` | PlayerState[] | 味方プレイヤー一覧（自分自身は含めない） |
| `opponents` | PlayerState[] | 相手プレイヤー一覧 |
| `ball` | BallState | ボールの状態 |
| `goals` | GoalInfo[] | フィールド上のゴール情報 |

```json
{
  "tick": 12345,
  "match_state": "PLAYING",
  "score": { "home": 1, "away": 0 },
  "self": {
    "player_id": "home-01",
    "team": "home",
    "position": [12.3, 1.0, 8.5],
    "velocity": [0.2, 0.0, 0.1],
    "role": "FW",
    "current_action": "MOVE_TO",
    "status_flags": []
  },
  "teammates": [],
  "opponents": [],
  "ball": {
    "position": [15.2, 1.1, 9.1],
    "velocity": [0.8, 0.0, 0.3],
    "last_touch_player_id": "home-01",
    "possession_state": "NONE"
  },
  "goals": [
    { "team": "home", "line": [[0, 0, 0], [0, 5, 0]] },
    { "team": "away", "line": [[100, 0, 0], [100, 5, 0]] }
  ]
}
```

## 2.4 PlayerState DTO

FR-003で定義したAIプレイヤーの保持情報に対応する。

| フィールド | 型 | 説明 |
|---|---|---|
| `player_id` | string | プレイヤー一意ID |
| `team` | string | `home` または `away` |
| `position` | [x,y,z] | 現在位置 |
| `velocity` | [x,y,z] | 現在速度 |
| `role` | string | ポジション種別（MVPでは未使用可、将来拡張用） |
| `current_action` | string | 直前に適用されたAction種別 |
| `status_flags` | string[] | 状態フラグ（例：`STUNNED` 等、初期は空配列でよい） |

## 2.5 BallState DTO

FR-002で定義したボールの保持情報に対応する。

| フィールド | 型 | 説明 |
|---|---|---|
| `position` | [x,y,z] | ボール位置 |
| `velocity` | [x,y,z] | ボール速度 |
| `last_touch_player_id` | string \| null | 最終接触プレイヤーID |
| `possession_state` | string | `NONE` \| `CONTESTED` \| `<player_id>`（所有プレイヤーIDまたは近接接触状態を表す暫定値。詳細はMilestone 1実装時に確定） |

## 2.6 GoalInfo DTO

| フィールド | 型 | 説明 |
|---|---|---|
| `team` | string | どちらのチームのゴールか（このゴールに入れられると相手チームが失点） |
| `line` | [[x,y,z],[x,y,z]] | ゴールラインを表す2点（暫定表現。フィールド定義確定時に見直す） |

## 2.7 Action DTO

FR-007・[01_requirements.md](./01_requirements.md) 6.2節のAction一覧に対応する。

| `type` | 必須パラメータ | 説明 |
|---|---|---|
| `MOVE_TO` | `target: [x, z]` | 指定座標への移動 |
| `PASS` | `target_player_id: string` | 指定プレイヤーへのパス |
| `SHOOT` | `target: [x, z]` | 指定方向・地点へのシュート |
| `KICK` | `direction: [x, z]`, `power: number` | 方向・強さを指定したキック |
| `STOP` | なし | 停止（デフォルトActionのフォールバック先、Q-004） |

```json
{
  "player_id": "home-01",
  "type": "MOVE_TO",
  "params": { "target": [20.0, 10.0] }
}
```

---

# 3. REST API（PoC、Milestone 0〜1で実装）

## 3.1 GET /api/v1/match/state

現在のGame Stateを取得する（FR-006）。

- リクエスト：クエリパラメータ `player_id`（どのプレイヤー視点のStateを返すか）を必須とする
- レスポンス：`200 OK` + GameState DTO（2.3節）
- エラー：指定した `player_id` が存在しない場合は `404 Not Found`（4章のエラー形式に従う）

```http
GET /api/v1/match/state?player_id=home-01
```

## 3.2 POST /api/v1/player/action

指定プレイヤーにActionを適用する（FR-007）。

```http
POST /api/v1/player/action
Content-Type: application/json

{
  "player_id": "home-01",
  "type": "KICK",
  "params": { "direction": [1.0, 0.0], "power": 0.8 }
}
```

- レスポンス（成功時）：`202 Accepted`
  ```json
  { "accepted": true, "applied_tick": 12345 }
  ```
- レスポンス（不正Action時）：`400 Bad Request` + エラー形式（4章）
- **同一tick内の多重送信ルール（暫定）**：同一プレイヤー・同一tick内に複数回POSTされた場合、最後に受理したActionのみを有効とする（[02_system_architecture.md](./02_system_architecture.md) 3.2節）

## 3.3 POST /api/v1/match/start

試合を開始する（FR-008）。`seed` は必須パラメータとする（D-010）。

```http
POST /api/v1/match/start
Content-Type: application/json

{
  "seed": 12345,
  "home_team": { "player_ids": ["home-01"] },
  "away_team": { "player_ids": ["away-01"] }
}
```

- レスポンス：`200 OK` + `{ "match_id": "...", "match_state": "READY" }`
- `seed` を省略した場合は `400 Bad Request` とする（D-010の再現性要件を担保するため必須化）

## 3.4 POST /api/v1/match/reset

試合を初期状態にリセットする。

```http
POST /api/v1/match/reset
```

- レスポンス：`200 OK` + `{ "match_state": "READY" }`

## 3.5 POST /api/v1/match/stop

試合を停止する。

```http
POST /api/v1/match/stop
```

- レスポンス：`200 OK` + `{ "match_state": "FULLTIME" }`

## 3.6 PoCにおける疑似同期（Q-003）

WebSocket移行前のPoCでは、Python側が以下のポーリングループで疑似的にtick同期を行う（[02_system_architecture.md](./02_system_architecture.md) 3.5節）。

```text
loop:
  GET /api/v1/match/state
  Action を決定する
  POST /api/v1/player/action
```

この方式では、Minecraft側の決定間隔（Decision Interval）と、Python側のポーリング間隔が一致しない場合がある点に注意する。厳密なtick同期はMVP（WebSocket、7章）で実現する。

---

# 4. エラー形式（共通）

すべてのエラーレスポンスは以下の形式に統一する。

```json
{
  "error_code": "INVALID_ACTION",
  "message": "Unknown action type: FOO"
}
```

| `error_code` | HTTPステータス | 発生条件 |
|---|---|---|
| `INVALID_ACTION` | 400 | Action種別が不明、または必須パラメータ不足 |
| `PLAYER_NOT_FOUND` | 404 | 指定 `player_id` が存在しない |
| `MATCH_NOT_FOUND` | 404 | 指定 `match_id` が存在しない、または試合未開始 |
| `INVALID_MATCH_STATE` | 409 | 現在の試合状態では受理できない操作（例：FULLTIME中のAction送信） |
| `SEED_REQUIRED` | 400 | `match/start` に `seed` が指定されていない |

エラーコード一覧は実装を進める中で追加され得る。追加時は本書を更新する。

---

# 5. 不正Action・通信断時の扱い（FR-005、NFR-006）

- 通信そのものが失敗した場合（タイムアウト・接続断）、Minecraft側は試合を異常終了させず、当該プレイヤーには直前のActionを継続させるか、デフォルトAction（`STOP`）を適用する（Q-004）
- 1tick内で有効なActionが得られなかった場合でも試合進行は停止しない（FR-005受け入れ基準）
- 具体的なタイムアウト時間（T_ai）は未確定であり、[03_roadmap_and_milestones.md](./03_roadmap_and_milestones.md) Milestone 0での暫定計測結果をもとに決定する

---

# 6. tick同期プロトコル（MVP、Milestone 2で実装）

[02_system_architecture.md](./02_system_architecture.md) 2.5節・3.5節の内容を、通信仕様として整理したものである。詳細な設計判断は同ドキュメントを正とする。

- 決定間隔（Decision Interval）に該当するtickでのみ、Minecraft側からAI側へ同期要求を行う
- 決定間隔外のtickでは、直前に受理したActionに従って物理・移動を継続し、通信は発生させない
- 決定間隔に該当するtickでは、Minecraft側がGameState DTOを生成し、AI側の応答をtick上限時間 `T_ai` まで待つ
- `T_ai` 以内に有効なActionを受信できた場合はそれを適用し、超過した場合はデフォルトAction（`STOP`）を適用する

Decision Intervalの具体値・`T_ai`の具体値はいずれも未確定（[01_requirements.md](./01_requirements.md) 10章）。

---

# 7. WebSocket API（MVP、暫定案・未確定）

D-004により、Milestone 2着手時にRESTからWebSocketへ移行する。以下は現時点の暫定案であり、Milestone 2で確定させる。

## 7.1 接続

```text
ws://127.0.0.1:<port>/api/v1/ws?player_id=home-01
```

## 7.2 メッセージ形式（案）

Minecraft → AI（tick境界通知、決定間隔に該当するtickのみ送信）：

```json
{
  "type": "state_update",
  "state": { /* GameState DTO、2.3節 */ }
}
```

AI → Minecraft（Action応答）：

```json
{
  "type": "action",
  "action": { /* Action DTO、2.7節 */ }
}
```

- 1つの `state_update` に対し、`T_ai` 以内に `action` が返らない場合は、RESTと同様にデフォルトActionへフォールバックする（Q-004）
- 上記メッセージ形式・フレーミング・再接続時の挙動は未確定であり、Milestone 2実装時にPoCでの検証結果を踏まえて確定する

---

# 8. Match Control API 補足（FR-008）

- `match/start` は固定バージョン（1.20.1）のサーバー設定と組み合わせることで、同一Seed・同一条件での再実行を可能にする（NFR-001）
- 再現性の検証は、同一 `seed` で `match/start` を複数回実行し、Match Log（[01_requirements.md](./01_requirements.md) 8.1節）が一致することを確認する方法を想定する。具体的な検証手順はMilestone 1で定める

---

# 9. 未決定事項

- WebSocketの具体的なメッセージ形式・再接続仕様（7章）
- `possession_state` の具体的な値の仕様（2.5節）
- `GoalInfo.line` の表現方法（フィールド定義確定後に見直す）
- エラーコード一覧の網羅性（実装を進めながら追加）
- Decision Interval・`T_ai` の具体値（[01_requirements.md](./01_requirements.md) 10章、Milestone 0の計測結果に依存）

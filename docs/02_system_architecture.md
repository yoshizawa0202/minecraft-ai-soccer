# システム構成案

# 0. 本書の位置づけ

本書は、01_requirements.md で確定した意思決定事項（D-001〜D-010, Q-001〜Q-007）を実装可能な構成へ落とし込むものである。主要な決定事項と本書での反映箇所は以下の通り。

| ID | 決定内容 | 反映箇所 |
|---|---|---|
| D-001 | Fabric採用 | 2章 |
| D-002 | 専用サーバーで実行 | 2章 |
| D-003 | Python連携 | 4章 |
| D-004 | PoCはREST、MVPはWebSocket | 3章、3.5 |
| D-005 | 抽象Action | 3.2、6章 |
| D-006 | MVPは1vs1 | 2.1 |
| D-007 | 簡略ルール | 2.1 |
| D-008 | ログはJSONL | 5章 |
| D-009 | Gymnasium互換 | 4.1 |
| D-010 | Seed固定必須 | 2.1、3.3 |
| Q-002 | ボール＝既存モブ拡張＋自前物理、外部MOD不使用 | 2.2 |
| Q-003 | tick同期＝同期リクエスト方式 | 3.5 |
| Q-004 | AI推論はtick上限あり、超過時はデフォルトActionへフォールバック | 2.5、3.5 |
| Q-005 | 試合可視化はMinecraft画面＋リプレイデータ併用 | 2.5、5.1 |
| Q-006 | AIプレイヤー＝既存モブ拡張、試合準備コマンドで生成 | 2.3 |
| Q-007 | 当たり判定はMinecraft標準をそのまま利用 | 2.3 |

---

# 1. 全体構成

推奨する初期構成は以下。

```text
┌─────────────────────────────────────────────┐
│         Minecraft Dedicated Server           │
│              (Fabric, 1.20.1固定)            │
│                                             │
│  ┌─────────────┐  ┌─────────────────────┐  │
│  │ MatchManager│  │ Football Simulation │  │
│  └─────────────┘  └─────────────────────┘  │
│           │                  │               │
│  ┌────────▼──────────────────▼───────────┐  │
│  │          Game State Manager           │  │
│  └─────────────────┬─────────────────────┘  │
│                    │                        │
│  ┌─────────────────▼─────────────────────┐  │
│  │        Tick Synchronizer              │  │
│  └─────────────────┬─────────────────────┘  │
│              API / WebSocket                │
└────────────────────┼────────────────────────┘
                     │ localhost限定 (NFR-008)
                     ▼
┌─────────────────────────────────────────────┐
│              Python AI Platform             │
│                                             │
│  ┌───────────────────────────────────────┐  │
│  │ Environment Adapter                   │  │
│  └──────────────────┬────────────────────┘  │
│                     ▼                       │
│  ┌───────────────────────────────────────┐  │
│  │ Agent / Policy                        │  │
│  │ Rule Based → RL → Team AI             │  │
│  └──────────────────┬────────────────────┘  │
│                     ▼                       │
│  ┌───────────────────────────────────────┐  │
│  │ Training / Evaluation                 │  │
│  └──────────────────┬────────────────────┘  │
└─────────────────────┼───────────────────────┘
                      ▼
             Experiment Data
                      │
              ┌───────┴────────┐
              ▼                ▼
          JSONL/SQLite     TensorBoard
```

実行形態は専用サーバー（D-002）とし、AI試合の自動実行と再現性を担保する。Minecraft側とAI側の通信はlocalhost限定とし、外部ネットワークへは公開しない（NFR-008）。

Minecraft tickは、Tick Synchronizerを介した外部AIとの同期が完了するまで進行をブロックする（Q-003）。詳細は2.5節・3.5節を参照。

---

# 2. Minecraft側

## 2.1 MatchManager

責務：

- 試合開始
- キックオフ
- スコア管理
- ゴール判定
- 試合終了
- リセット
- Seed管理（起動時に指定されたSeedを適用し、同一条件での再実行を可能にする）

状態遷移（FR-004）：

```text
READY → KICKOFF → PLAYING ⇄ GOAL
                      ↓
                  HALFTIME
                      ↓
                  PLAYING
                      ↓
                  FULLTIME
```

MVPでは簡略ルールを採用する（D-007）。ファウル、オフサイド、コーナー、スローインは扱わない。ボールが場外へ出た場合は中央または直前位置近傍から再開する。MVP試合形式は1vs1固定とする（D-006）。

## 2.2 BallEntity（旧称: FootballEntity）

実装方針（Q-002）：

- 既存モブを拡張し、移動AI・攻撃AI等の標準行動を無効化した上で、速度ベクトルの直接付与のみで物理を制御する
- 外部MODのボールEntityは流用しない。ライセンス（多くはAll Rights Reserved）またはMod基盤の不一致（Forge向け）により、そのまま組み込める候補が存在しないため
- 物理制御が既存モブ拡張では不足する場合のみ、後続フェーズでカスタムEntity化を検討する（10章）

保持情報：

- Position
- Velocity
- 最終接触プレイヤー
- 所有状態または近接接触状態
- 物理状態

基本動作：

- 転がる
- 空中を飛ぶ
- プレイヤーと衝突する（当たり判定はMinecraft標準を利用、Q-007）
- キックされる
- ゴールに入る
- 場外へ出る

## 2.3 AIPlayerEntity

実装方針（Q-006, Q-007）：

- 既存モブを拡張し、AIプレイヤーとして扱う
- 試合準備コマンドによって、指定チーム・人数分のAIプレイヤー用モブを試合開始位置に生成する
- 当たり判定はMinecraft標準のものをそのまま利用し、独自コリジョンは実装しない

保持情報：

- Position
- Velocity
- Team
- Player ID
- Role
- Current Action
- 状態フラグ

初期Action：MOVE, KICK, PASS, SHOOT, STOP

無効なActionを受信した場合は、安全に無視するかエラー応答を返す（FR-003, FR-007）。AIそのものの意思決定はPython側に置く。

## 2.4 GameStateManager

Minecraft内部の状態をAIが利用できる形式へ変換する。

```text
Minecraft Internal State
        ↓
GameState DTO
        ↓
JSON
        ↓
External AI
```

Minecraft内部Entity表現と外部公開DTOは明確に分離する（NFR-002）。DTOにはtick番号、スコア、自プレイヤー情報、ボール情報、相手プレイヤー情報、フィールド/ゴール情報、試合状態を含める（FR-006）。

## 2.5 Tick Synchronizer

Q-003（tick同期＝同期リクエスト方式）とQ-004（tick上限＋デフォルトActionフォールバック）を実装するコンポーネント。

責務：

- 決定間隔（Decision Interval、後述）に該当するtickでMinecraftの進行を一時停止し、GameState DTOを生成してAI側とのやり取りを仲介する
- AIからのAction応答を、tick上限時間内で待機する
- 上限時間を超過した場合はデフォルトAction（例：STOP）へフォールバックし、試合進行を止めない
- 決定間隔に該当しないtickでは、各プレイヤーが直前に受理したAction（MOVE_TO等）に従って物理・移動をそのまま継続し、AIとの通信を発生させずにMinecraft本来の速度でtickを進行する
- 通信断・タイムアウトが発生しても試合を異常終了させない（FR-005受け入れ基準）

### 決定間隔（Decision Interval）

Minecraft画面での観戦時にAIプレイヤーの動きが自然に見えること（Q-005）と、tick同期の再現性（D-010）を両立するため、段階的に導入する。

- **フェーズ1（MVPデフォルト）**：AIへの問い合わせは毎tickではなく、固定の決定間隔（数tickに1回）で行う。決定間隔外のtickではAI通信を待たずに物理演算のみを継続するため、毎tickブロッキングする場合に比べてMinecraft本来の速度に近いtick進行となり、観戦時の引っかかりを抑えられる。具体的な間隔値は未決定であり、PoCでの計測結果をもとに決定する（10章）
- **フェーズ2（将来拡張）**：KICK/PASS/SHOOTの判定圏内に入った場合に決定間隔を短縮する、または目的地到達やボール保持者変化などのイベント発生時に即座に再問い合わせを行う、といった可変頻度化を検討する。フェーズ1の運用結果を踏まえ、Milestone 2以降で導入要否を判断する。切り替え条件は必ずゲーム状態（例：ボールとの距離）のみに基づく決定的な条件とし、壁時計時間や到着タイミングに依存させない（D-010の再現性を損なわないため）

将来的な高速化（NFR-007）に備え、動作モードを切り替え可能な設計とする。詳細は3.5節・10章を参照。

- 同期モード（Sync Mode）：MVPのデフォルト。決定間隔ごとにAI応答を待つ。デバッグしやすく挙動を追跡しやすい（Q-003の主目的）
- 高速モード（Batch/Async Mode、将来）：複数tick分をまとめて送受信、またはtickスキップにより実時間より高速に進行させる。RISK-002（学習速度）への対策

---

# 3. 通信層

初期PoCではHTTP RESTでもよいが、tick単位で高頻度通信する場合はWebSocket等を検討する（D-004）。API・WebSocketともにlocalhost限定でリッスンし、外部ネットワークへは公開しない（NFR-008）。

## 3.1 State取得

```http
GET /api/v1/match/state
```

## 3.2 Action送信

```http
POST /api/v1/player/action
```

同一tick内の多重送信は、最後に受理したActionのみを有効とする（FR-007、暫定方針）。不正なActionにはエラーを返す。

## 3.3 Match制御

```http
POST /api/v1/match/start   # body: { seed, home_team, away_team, ... }
POST /api/v1/match/reset
POST /api/v1/match/stop
```

`match/start` はSeed指定を必須パラメータとする（D-010, FR-008）。固定バージョン（1.20.1）のサーバー設定と組み合わせることで、同一条件での再実行を可能にする。

## 3.4 API設計方針

- バージョンをURLに含める
- Minecraft内部Entityを直接外部へ公開しない
- Game State DTOを境界とする
- Action DTOを境界とする

## 3.5 tick同期プロトコル

Q-003・Q-004を満たすため、決定間隔（2.5節）に該当するtickでのみAIとの同期を行う。決定間隔外のtickでは、直前に適用したActionに従って物理・移動を継続するのみで、AIとの通信は発生しない。

```text
決定間隔外のtick
   ↓
直前のActionに従って物理・移動を継続（AI通信なし）
   ↓
tick完了 → 次tickへ

決定間隔に該当するtick N
   ↓
Tick Synchronizer が GameState DTO を生成
   ↓
AI 側へ通知 / AI 側が状態取得
   ↓
AI が Action を決定（tick上限 T_ai）
   ↓ T_ai 以内に受信          ↓ T_ai 超過
Action を適用                デフォルトAction（STOP等）を適用
   ↓                            ↓
tick N 完了 → tick N+1 へ進行
```

- PoC（REST）では、AI側がポーリングでstate取得→action送信を行う疑似同期とする
- MVP（WebSocket）では、Minecraft側からのtick境界通知に対してAIが応答するプッシュ型同期へ移行する（D-004）
- いずれの方式でも、決定間隔のtickで有効なActionが得られなかった場合は試合進行を止めない（NFR-006）
- 決定間隔はまず固定値で導入し（2.5節フェーズ1）、KICK/PASS/SHOOT等の判定圏内での間隔短縮やイベント駆動の即時問い合わせ（2.5節フェーズ2）は後続フェーズで検討する

---

# 4. Python AI Platform

## 4.1 Environment Adapter

Minecraft APIとRL環境の差を吸収する。Gymnasium互換インターフェース（D-009）として、以下を提供する。

```text
Minecraft API
      ↓
Environment Adapter
      ↓
Gymnasium Environment (reset / step / done)
      ↓
RL Agent
```

- `reset()`：Match Control APIの`match/start`（Seed指定込み）に対応する
- `step(action)`：Action APIへのAction送信とState取得の1往復に対応する
- `done`：MatchManagerの状態がFULLTIMEになったこと、または規定tick到達を条件とする

これにより、将来的にMinecraftを使わない高速な簡易シミュレータへ差し替えることも可能にする（NFR-005）。

## 4.2 Agent

初期：

```text
RuleBasedAgent
```

次段階：

```text
RLAgent
```

将来：

```text
TeamAgent
TacticalAgent
LLMCoach
```

## 4.3 Reward Interface

Environment Adapterは、GameStateの差分とEvent（ゴール、パス成功、ボール奪取等）からRewardを算出する。初期Reward値は要件定義7.2節の仮値を用い、学習状況に応じて調整する。

---

# 5. データ層

## 5.1 ログ種別

Q-005（試合可視化はMinecraft画面＋リプレイデータ併用）を踏まえ、用途に応じて3種類のデータを扱う。

- **Match Log**：tick単位の詳細記録。Match ID, Seed, Tick, Match State, Player ID, Team, Position, Velocity, Ball Position, Ball Velocity, Action, Reward, Score, Eventを含む。AI判断と結果の突合、学習データとして利用する
- **Match Stats**：試合単位の集計。得点、被得点、シュート数、勝敗、試合時間/総tick数。将来的にパス数・保持率等を追加する
- **Replay Data**：目視確認・デバッグ用の軽量時系列。Tick, Ball Position, Player Position, Action, Score, Eventを含む。MVPではMatch Logのサブセットとして共有し、専用フォーマットの要否は後続フェーズで判断する

保存形式：

初期：

```text
JSONL
```

試合数が増えたら：

```text
SQLite
```

さらに大量学習する場合：

```text
Parquet
Object Storage
```

などを検討する。

---

# 6. AIレイヤー

## Level 1: Individual Action

```text
Player
 ↓
MOVE / PASS / SHOOT
```

## Level 2: Individual Policy

```text
Player State
 ↓
Neural Network
 ↓
Action
```

## Level 3: Team Policy

```text
Team State
 ↓
Team AI
 ↓
Player Actions
```

## Level 4: Tactical AI

```text
Game Situation
 ↓
Tactical Decision
 ↓
Team Policy
```

## Level 5: LLM Coach

```text
Match Analysis
 ↓
LLM
 ↓
Tactical Instruction
 ↓
Team AI
```

---

# 7. 推奨Repository構成

```text
minecraft-ai-soccer/
├─ README.md
├─ docs/
│  ├─ 01_requirements.md
│  ├─ 02_system_architecture.md
│  └─ 03_roadmap_and_milestones.md
│
├─ minecraft-mod/
│  ├─ src/
│  └─ build.gradle
│
├─ ai/
│  ├─ agents/
│  ├─ environments/
│  ├─ training/
│  ├─ evaluation/
│  └─ models/
│
├─ tools/
│  ├─ match_runner/
│  └─ replay/
│
├─ experiments/
│  └─ README.md
│
└─ data/
   └─ .gitkeep
```

---

# 8. 重要な設計原則

### 原則1：MinecraftとAIを分離

Minecraft ModにAIロジックを詰め込まない。

### 原則2：Game Stateを共通インターフェース化

```text
Minecraft
   ↓
GameState
   ↓
AI
```

を基本とする。

### 原則3：Actionを抽象化

```text
MOVE_TO
PASS
SHOOT
```

から始める。

### 原則4：高速化を前提に設計

最終的には人間が観戦するMinecraftと、学習用の高速シミュレーションを分離できる設計を目指す。

### 原則5：同期をブロッキングにしても試合進行を止めない

tick同期はAI応答を待つブロッキング方式（Q-003）とするが、ブロッキングは決定間隔に該当するtickのみで発生させ（2.5節）、タイムアウト時はデフォルトActionへフォールバックすることで、通信断や推論遅延によって試合が停止しないようにする（Q-004, NFR-006）。

---

# 9. 将来的な並列化

大量学習では、

```text
             Training Manager
                    │
       ┌────────────┼────────────┐
       ▼            ▼            ▼
 Minecraft #1   Minecraft #2   Minecraft #3
       │            │            │
       └────────────┼────────────┘
                    ▼
                Experience
                    ▼
                  Agent
```

という構成を目指せる。

最初から実装する必要はないが、Match ID、Seed、Episode IDなどをデータモデルに含めると移行しやすい。

---

# 10. 未決定事項への設計上の対応方針

01_requirements.md 10章の未決定事項に対する、現時点の設計上の対応の方向性を示す。いずれも最終決定ではなく、実装・検証を通じて確定する。

- **Fabric採用時の具体的なMod開発テンプレート**：未着手。Milestone 0（技術検証）で選定する
- **RESTからWebSocketへ移行する時点**：PoCではREST（3.1〜3.3）を維持し、Milestone 2（AI Player 1vs1）着手時にWebSocket（3.5節のプッシュ型同期）へ移行することを暫定目安とする
- **ボールの物理精度の許容範囲**：既存モブ＋速度ベクトル制御方式（2.2節）で不足が判明した時点で、カスタムEntity化を検討する
- **AIの1判断あたりの具体的な制限時間**：Tick Synchronizer（2.5節）のtick上限として実装する。具体的なms値は未決定であり、PoCでの計測結果をもとに決定する
- **AIへの問い合わせ頻度（決定間隔）**：MVPでは固定tick間隔（2.5節フェーズ1）から開始する。具体的な間隔値は未決定であり、観戦時の見え方とAI応答性能を踏まえてPoC〜Milestone 2で決定する。KICK/PASS/SHOOT等の判定圏内での間隔短縮やイベント駆動の即時問い合わせ（2.5節フェーズ2）は、フェーズ1の運用結果を見てMilestone 2以降で導入要否を判断する
- **リプレイ機能の保存粒度と再生形式**：5.1節でMatch Logのサブセットとして暫定的に扱う。専用フォーマット・再生ツールの要否はMilestone 1以降で判断する
- **NFR-006（tick同期・タイムアウトフォールバック）とNFR-007（リアルタイムより高速な実行）の両立**：Tick Synchronizerに同期モード／高速モードの切り替えを持たせる方向性を示す（2.5節）。高速モードの具体設計（Batch化、tickスキップ等）はMilestone 4（強化学習）以降で検討する

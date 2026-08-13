# ロードマップ・開発サイクル

# 0. 本書の位置づけ

本書は、01_requirements.md（D-001〜D-010, Q-001〜Q-007）と02_system_architecture.mdで確定・設計した内容を、マイルストーン単位の実行計画へ落とし込むものである。主要な決定事項・未決定事項と本書での反映箇所は以下の通り。

| ID | 決定内容 / 未決定事項 | 反映箇所 |
|---|---|---|
| D-001 | Fabric採用（Mod開発テンプレートは未選定） | Milestone 0 |
| D-002 | 専用サーバーで実行 | Milestone 0〜1 |
| D-004 | PoCはREST、Milestone 2着手時にWebSocketへ移行 | Milestone 0〜2 |
| D-008 | ログはJSONL（Match Log / Match Stats / Replay Data） | Milestone 1、7 |
| D-009 | Gymnasium互換 | Milestone 3 |
| D-010 | Seed固定必須 | Milestone 1以降すべて |
| Q-002 | ボール＝既存モブ拡張＋自前物理、外部MOD不使用 | Milestone 1 |
| Q-003/Q-004 | Tick Synchronizer（同期リクエスト、tick上限＋デフォルトActionフォールバック） | Milestone 2 |
| Q-005 | リプレイデータはMVPから最低限保存する | Milestone 1 |
| Q-006/Q-007 | AIプレイヤー＝既存モブ拡張、試合準備コマンド生成、当たり判定は標準利用 | Milestone 2 |
| 未決定 | AI判断の制限時間（T_ai）の暫定値計測 | Milestone 0 |
| 未決定 | 決定間隔（Decision Interval）の具体値・フェーズ2導入判断 | Milestone 2以降 |
| 未決定 | NFR-006とNFR-007の両立（高速モード具体設計） | Milestone 4 |

---

# 1. 開発方針

以下の4段階で開発する。

```text
Proof of Concept
      ↓
MVP
      ↓
AI Learning
      ↓
Advanced Simulation
```

各マイルストーンでは「次の段階へ進める最小限の成果物」を完成させる。

---

# 2. Milestone 0：技術検証

## 目的

Minecraftと外部Pythonプロセスを接続できることを確認する。

## 作業

- Minecraft Java Edition環境構築（1.20.1固定、Q-001）
- Fabric（D-001）採用によるMod開発テンプレートの選定
- 最小Mod作成
- Minecraftから外部APIへの通信（PoCはREST、D-004）
- PythonからMinecraftへの通信
- Game Stateの取得
- Actionの送信
- AI判断の制限時間（T_ai）の暫定計測（10章未決定事項、Milestone 2でのtick上限設計に利用）

## 完了条件

```text
Python
 ↓
MOVE
 ↓
Minecraft上のテスト用Entityが移動
```

が成立する。

## 成果物

- Minecraft Mod PoC
- Python Client
- 通信仕様書
- 開発環境構築手順

---

# 3. Milestone 1：サッカーシミュレーション基盤

## 目的

AIなしでもサッカーの基本ループを成立させる。

## 作業

- フィールド
- ゴール
- ボールEntity（既存モブ拡張＋自前物理、外部MOD不使用、Q-002）
- ボール物理（速度ベクトル制御。当たり判定はMinecraft標準を利用し独自コリジョンは実装しない、Q-007）
- キック
- ゴール判定
- 試合状態管理（MatchManager状態遷移、起動時Seed適用を含む、D-010）
- 試合リセット
- 最低限のリプレイ用データ保存（Tick, Ball Position, Player Position, Action, Score, Event。Q-005、8.3節）

## 完了条件

人間の操作またはテスト用スクリプトによって、

```text
キック
 ↓
ボール移動
 ↓
ゴール
 ↓
スコア加算
 ↓
リスタート
```

が成立する。同一Seedで再実行した場合に同じ結果が再現されることを確認する（NFR-001）。

## 成果物

- サッカー場・ゴール・ボールEntityを含むMod
- Match Log / Replay Data（JSONL、D-008）の最小実装

---

# 4. Milestone 2：AI Player 1vs1

## 目的

AIが自律的にサッカーをプレイする。

## 作業

- AI Player Entity（既存モブ拡張、試合準備コマンドによる生成、Q-006）
- Game State API
- Action API
- REST（PoC）からWebSocket（プッシュ型同期）への移行（D-004）
- Tick Synchronizer実装（同期リクエスト方式、Q-003）
- 決定間隔（Decision Interval）フェーズ1（固定tick間隔）の導入・値決定
- AI推論のtick上限とデフォルトActionフォールバック実装（Q-004, NFR-006）
- Rule Based Agent
- ボール追跡
- シュート
- ゴールへの移動
- 簡易守備

## 完了条件

AI vs AIで1vs1の試合が成立する。通信断・タイムアウト発生時もデフォルトActionへフォールバックし、試合が停止しないことを確認する。

```text
AI A ⚽ AI B
```

## 将来検討事項

決定間隔フェーズ2（KICK/PASS/SHOOT判定圏内での間隔短縮、イベント駆動の即時問い合わせ）は、フェーズ1の運用結果を見て本マイルストーン以降で導入要否を判断する（2.5節）。

---

# 5. Milestone 3：AI環境の標準化

## 目的

AIをMinecraftの実装から切り離す。

## 作業

- Environment Adapter
- Gymnasium互換インターフェース
- Observation Space
- Action Space
- Reward Interface（GameStateの差分とEventからRewardを算出、4.3節）
- Reward設計
- Episode管理
- Seed管理

## 完了条件

AIコードからMinecraft固有コードへの依存を最小化する。

---

# 6. Milestone 4：強化学習

## 目的

ルールベースではなく、AI自身が行動を学習する。

## 作業

- RL Agent
- Policy
- Reward
- Training Loop
- Checkpoint
- Evaluation
- TensorBoard
- 学習データ保存
- 高速モード（Batch/Async Mode）の検討・実装（RISK-002対策）
- NFR-006（tick同期・タイムアウトフォールバック）とNFR-007（実時間より高速な実行）の両立設計（10章未決定事項）

## 完了条件

学習前後で、

- ゴール率
- 勝率
- ボール保持
- シュート成功率

などの指標が改善することを確認する。

---

# 7. Milestone 5：2vs2

## 目的

チームプレイの最小単位を実現する。

## 作業

- 複数AI
- Team ID
- 味方認識
- パス
- パス対象選択
- ポジショニング
- 簡易協調

## 完了条件

```text
AI A ── AI B
  VS
AI C ── AI D
```

でAI同士が協調してプレイする。

---

# 8. Milestone 6：5vs5

## 目的

チーム戦術を導入する。

## 作業

- FW / MF / DF / GK
- ポジション
- フォーメーション
- 攻撃
- 守備
- カウンター
- プレス

## 完了条件

複数ポジションを持つチームが成立する。

---

# 9. Milestone 7：大量試合・評価基盤

## 目的

AI同士を大量に戦わせる。

## 作業

- 自動試合生成
- Episode管理
- Seed管理
- 試合結果保存
- 統計集計
- リプレイ
- 評価スクリプト
- 並列実行PoC

## 完了条件

```text
100試合
 ↓
統計
 ↓
AI評価
```

を自動実行できる。

---

# 10. Milestone 8：11vs11

## 目的

本格的なチームスポーツシミュレーションへ拡張する。

## 作業

- 11人編成
- GK
- フォーメーション
- オフサイド
- ファウル
- セットプレー
- スタミナ
- 選手役割

## 完了条件

簡略化された11vs11試合が自動実行できる。

---

# 11. Milestone 9：戦術AI

## 目的

個々の選手だけでなくチームとして意思決定する。

```text
Game State
 ↓
Tactical AI
 ↓
Formation / Strategy
 ↓
Player AI
```

## 例

- ポゼッション重視
- カウンター
- ハイプレス
- リトリート
- サイド攻撃
- 守備ブロック

---

# 12. Milestone 10：LLM Coach

## 目的

LLMを高レベル戦術に利用する。

```text
試合ログ
 ↓
分析
 ↓
LLM Coach
 ↓
戦術指示
 ↓
Team AI
```

LLMに直接tick単位の操作をさせない。

---

# 13. Milestone 11：Vision AI

## 目的

構造化Game StateだけでなくMinecraft画面から状況を認識する。

```text
Minecraft Frame
 ↓
Vision Model
 ↓
Game Understanding
 ↓
Action
```

これは後段の研究・実験機能とする。

---

# 14. 開発サイクル

1マイルストーンを以下のサイクルで進める。

```text
要件
 ↓
設計
 ↓
実装
 ↓
単体テスト
 ↓
シミュレーションテスト
 ↓
評価
 ↓
改善
 ↓
マイルストーン判定
```

---

# 15. 1スプリントの進め方

1スプリントを1〜2週間程度とする。

## Planning

- 今回のゴールを1つ定義
- 完了条件を決める
- 技術的リスクを洗い出す

## Development

- Minecraft側実装
- Python側実装
- API実装
- テスト

## Experiment

AI関連では、実装だけでなく実験結果を記録する。

例：

```text
Experiment ID
Model
Reward
Episode
Win Rate
Goal Rate
Hyperparameters
Seed
```

## Review

- 目的を達成したか
- 学習結果は改善したか
- ボトルネックは何か
- 次の実験は何か

---

# 16. マイルストーン管理

各マイルストーンについて以下を記録する。

```markdown
## Milestone X

### Goal

### Tasks

- [ ] Task 1
- [ ] Task 2
- [ ] Task 3

### Acceptance Criteria

- [ ] Criterion 1
- [ ] Criterion 2

### Risks

- Risk 1

### Result

未完了
```

---

# 17. 優先順位

優先順位は以下とする。

```text
P0
Minecraft ↔ Python通信

P0
ボール物理

P0
Game State

P0
Action

P0
1vs1

P1
強化学習

P1
2vs2

P1
試合ログ

P2
5vs5

P2
大量試合

P2
戦術AI

P3
11vs11

P3
LLM Coach

P3
Vision AI
```

---

# 18. 最初の実装目標

最初に目指すべき完成形は以下。

```text
Minecraft
 ┌───────────────────────────┐
 │                           │
 │    AI A      ⚽      AI B │
 │                           │
 │       ┌───────────┐       │
 │       │   GOAL    │       │
 │       └───────────┘       │
 │                           │
 └───────────────────────────┘
             ↕
        Game State API
             ↕
          Python
             ↕
       Rule Based AI
```

ここまで完成すれば、以降はAIアルゴリズムの改善として段階的に発展させられる。

---

# 19. 最大の技術リスク

## RISK-001 Minecraftのtick速度

AIとの通信がtickごとに発生すると通信・処理コストが大きくなる。

対策（Tick Synchronizer、Q-003/Q-004、2.5節）：

- 決定間隔（Decision Interval）による問い合わせ頻度の間引き
- WebSocketへの移行（Milestone 2）
- Observation頻度の調整
- Actionの有効tick数を持たせる（決定間隔外は直前Actionを継続）
- 将来的な高速モード（Batch/Async Mode、Milestone 4）

## RISK-002 学習速度

Minecraftそのものを毎回シミュレーションすると学習が遅い可能性がある。

対策：

```text
Minecraft
= 可視化・検証

軽量Simulator
= 大量学習
```

という二層構成を将来的に検討する。

## RISK-003 Reward設計

Rewardが不適切だと、AIが意図しない行動を学習する。

対策：

- Sparse Reward
- Shaping Reward
- 評価指標の複数化
- 人間プレイとの比較

を段階的に検証する。

## RISK-004 マルチエージェント学習

11vs11では学習が難しくなる。

対策：

```text
1vs1
 ↓
2vs2
 ↓
5vs5
 ↓
11vs11
```

と段階的に拡張する。

---

# 20. 最終的な到達イメージ

```text
                 ┌──────────────┐
                 │  LLM Coach   │
                 └──────┬───────┘
                        ↓
                Tactical AI
                        ↓
                Team Policy
                        ↓
             ┌──────────┴──────────┐
             ↓          ↓           ↓
          Player AI  Player AI   Player AI
             └──────────┬──────────┘
                        ↓
               Minecraft Simulation
                        ↓
                  Match Result
                        ↓
                Experiment System
                        ↓
                 Model Evaluation
                        ↓
                  Next Training
```

最終的には、AIが大量の試合を自動的に行い、

```text
学習
 ↓
試合
 ↓
評価
 ↓
再学習
 ↓
試合
```

を繰り返す実験環境を構築する。

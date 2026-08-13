# Minecraft AIサッカー：Observation / Action 学習設計リファレンス

作成日: 2026-08-11

## 1. 目的

本資料は、Minecraft上でAIサッカーを実現する際に、既存のサッカーAI・ゲームAI環境から以下を流用するための設計リファレンスである。

- Observation（観測）
- Action（行動）
- Reward（報酬）
- Step / Episode
- Multi-Agent
- Self-Play
- Curriculum Learning
- Minecraft Entity / Physicsとの接続方法

結論として、**GRF（Google Research Football）をサッカー固有設計の主軸、Unity ML-AgentsをRL環境設計の主軸、RoboCupをサッカーAIの戦術・状態設計の参考**とする。

---

# 2. 参考資料の位置付け

| 資料 | 主な用途 | 流用優先度 |
|---|---|---:|
| Google Research Football | Observation / Action / Scenario / 11v11 / PPO | ★★★★★ |
| Unity ML-Agents | Agent / Observation / Action / Reward / Multi-Agent / Self-Play | ★★★★★ |
| RoboCup Soccer Simulation 2D | サッカー状態・行動・戦術・チームAI | ★★★★☆ |
| Pyrus2D / RoboCup Base Team | ルールベースのプレイヤー・戦術実装 | ★★★☆☆ |
| SoccerTwos | 小規模Multi-Agent Soccer / Self-Play | ★★★★☆ |
| Gymnasium + RL framework | MinecraftをRL環境に接続 | ★★★★★ |

---

# 3. Google Research Football（GRF）

GRFは、ゲームエンジンをRL Environmentとして提供し、AIエージェントがEnvironment APIを通じてゲームを操作する設計になっている。

公式リポジトリにはEnvironment API、Observations & Actions、Scenarios、Multi-agent support、PPO training、Imitation Learning、pre-trained checkpoints、replay/logs等が含まれる。11vs11の事前学習済みPPO checkpointも提供されている。

### 時間粒度

GRFでは1 Actionを100ms単位で環境へ与える設計が説明されている。

Minecraftでは、

- Minecraft 20 TPS
- AI Decision Rate 5〜10 Hz

のように分離することを推奨する。

```text
Minecraft Tick: 20 TPS
        ↓
AI Decision: 5〜10 Hz
        ↓
Observation
        ↓
Action
```

### Observation

Minecraft版では、最初はVector Observationを推奨する。

#### 自分

```text
self.position.x
self.position.z
self.velocity.x
self.velocity.z
self.rotation
self.has_ball
```

#### ボール

```text
ball.position.x
ball.position.z
ball.velocity.x
ball.velocity.z
ball_distance
ball_direction
```

#### ゴール

```text
own_goal_relative_x
own_goal_relative_z
enemy_goal_relative_x
enemy_goal_relative_z
```

#### 周囲の選手

```text
nearest_teammate.relative_x
nearest_teammate.relative_z
nearest_enemy.relative_x
nearest_enemy.relative_z
```

#### 試合状態

```text
score_own
score_enemy
time_remaining
possession
```

最初からすべて入れず、段階的に追加する。

### Action

GRFの考え方をMinecraft用に抽象化する。

```text
Football Action
    ↓
Minecraft Control
```

Football Action:

```text
MOVE
TURN
SPRINT
PASS
SHOOT
DRIBBLE
TACKLE
```

Minecraft Control:

```text
forward
backward
left
right
look
velocity
kick impulse
```

AIはFootball Actionを出し、AdapterがMinecraft操作へ変換する。

### Action Space

MVPではDiscreteを推奨。

```text
movement:
0 idle
1 forward
2 backward
3 left
4 right

turn:
0 none
1 left
2 right

ball:
0 none
1 kick
```

将来的にキック強度・方向を細かく扱う場合はContinuous Actionを検討する。

---

# 4. Observation設計原則

Unity ML-Agentsでは、Observationにはタスク達成に必要な情報を含めるべきとされ、数値的・非視覚的情報にはVector Observationが適している。

したがって、

```text
Minecraft画面
    ↓
画像認識
```

ではなく、

```text
Minecraft内部状態
    ↓
正規化されたVector Observation
    ↓
PPO
```

を基本とする。

### 座標

Minecraft絶対座標を直接渡さず、

```text
playerX = 125.4
playerZ = -842.7
```

より、

```text
ball_relative_x = 0.35
ball_relative_z = -0.12
```

のような相対座標を使う。

### 正規化

可能な限り、

```text
[-1, 1]
```

または

```text
[0, 1]
```

に収める。

---

# 5. Reward設計

最初から複雑にしない。

## Phase 1

```text
+1.0 ゴール
-1.0 失点
```

## Phase 2

```text
+1.0 ゴール
-1.0 失点
+0.01 ボール保持
```

## Phase 3

```text
+1.0 ゴール
-1.0 失点
+0.01 ゴール方向への進展
+0.005 適切なパス
```

Reward shapingを増やしすぎると、AIがサッカーではなく報酬を稼ぐ行動を学ぶ可能性がある。

---

# 6. Episode / Curriculum

Minecraftの1試合を基本Episodeとする。

```text
Episode Start
    ↓
Kickoff
    ↓
Game Step
    ↓
...
    ↓
Goal / Timeout / Match End
    ↓
Episode End
```

ただし初期学習ではフル試合にしない。

```text
Level 1: ボールへ移動
Level 2: ボール保持
Level 3: ゴールへ移動
Level 4: シュート
Level 5: 1v1
Level 6: 2v2
Level 7: 攻撃 vs 守備
Level 8: 5v5
Level 9: 11v11
```

GRF Academyの考え方を参考にする。

---

# 7. Unity ML-Agentsから流用する設計

ML-Agentsの基本ループは、

```text
Environment
     ↓
Observation
     ↓
Policy
     ↓
Action
     ↓
Environment
     ↓
Reward
     ↓
next Observation
```

である。

Minecraftでは、

```text
Minecraft
    ↓
MinecraftSoccerEnvironment
    ↓
Observation
    ↓
Policy / PPO
    ↓
FootballAction
    ↓
Minecraft Adapter
    ↓
Minecraft
```

とする。

ML-AgentsはDiscrete / Continuous Action、Reward、Multi-Agent、Self-Play、BC、GAIL等をサポートしており、設計思想の参考になる。

---

# 8. Multi-Agent

最初は各選手を独立Agentとして扱う。

```text
Team A
P1 P2 P3 P4 P5

vs

Team B
P1 P2 P3 P4 P5
```

Agent:

```text
PlayerAgent
  ├── Observation
  ├── Action
  └── Reward
```

将来的には、

```text
individual reward
+
team reward
```

を検討する。

---

# 9. Self-Play

最終的には、

```text
Current Policy
      vs
Older Policy
```

などのSelf-Playを導入する。

これにより、固定された弱い相手に対してだけ強いPolicyになることを避けやすい。

---

# 10. RoboCup Soccer Simulation

RoboCupでは、ゲームサーバーとAIプレイヤーを分離している。

Minecraftにもこの設計思想を適用する。

```text
Minecraft Soccer Server
          │
          │ State
          ▼
      AI Player
          │
          │ Action
          ▼
Minecraft Soccer Server
```

特に参考にするもの：

- World Model
- Player State
- Ball State
- Positioning
- Passing
- Shooting
- Defense
- Team Strategy

RoboCup公式Simulation Leagueには、Simulator、soccer server、monitor、log player等のリソースが公開されている。

---

# 11. Pyrus2D / RoboCup Base Team

ルールベースAIのBaselineとして参考にする。

```text
World Model
    ↓
Situation Analysis
    ↓
Role / Position
    ↓
Decision
    ↓
Action
```

Minecraftでは、

```text
Minecraft State
    ↓
Soccer World Model
    ↓
Role
    ↓
AI Policy
    ↓
Action
```

とする。

RL導入前に、ルールベースAgentで試合を成立させるとデバッグしやすい。

---

# 12. Minecraft Entity設計

FabricではEntityをゲーム世界内の動的・相互作用可能なオブジェクトとして扱える。

今回の主要Entity候補：

```text
SoccerPlayerEntity
SoccerBallEntity
```

必要に応じて、

```text
GoalEntity
RefereeEntity
```

を追加する。

### Player

Mob系Entityをベースにする候補がある。

ただし、サッカーAIの移動をMinecraft標準Pathfindingに任せるのではなく、

```text
AI Policy
    ↓
Soccer Action
    ↓
Movement Controller
    ↓
Minecraft Entity
```

とする。

Pathfindingは補助用途に限定する。

---

# 13. Entity Attributes

FabricではVanilla AttributeとCustom AttributeをEntityへ追加できる。

候補：

```text
MOVEMENT_SPEED
```

などのVanilla Attributeに加えて、

```text
SPRINT_SPEED
ACCELERATION
KICK_POWER
KICK_RANGE
BALL_CONTROL
```

などのサッカー固有パラメータを検討できる。

ただし、

```text
Entity Attribute
```

と

```text
AI Observation
```

は分離する。

---

# 14. ボールEntity

ボールは独立した物理Entityとして設計することを推奨する。

最低限：

```text
position
velocity
owner
lastTouchPlayer
```

を保持する。

AIに必要なのは特に、

```text
ball.position
ball.velocity
ball.lastTouch
```

である。

---

# 15. Minecraft Physicsの利用方針

Minecraftの物理を全部そのままサッカーへ流用する必要はない。

推奨：

```text
Player
  ↓
Minecraft movement

Ball
  ↓
Minecraft collision / velocity

Kick
  ↓
Soccer-specific physics
```

例えば、

```text
AI
 ↓
SHOOT(power, direction)
 ↓
Soccer Physics
 ↓
ball.velocity
 ↓
Minecraft collision
```

とする。

AIが直接、

```text
ball.position = ...
```

と変更する設計は避ける。

---

# 16. PhysicsとAIの境界

重要な境界：

```text
AI
 ↓
「何をするか」
 ↓
Soccer Action
 ↓
Physics / Game Rules
 ↓
結果
 ↓
Observation
```

AIに物理計算を直接させない。

これにより、AIは「結果を操作する」のではなく「行動を選択する」。

---

# 17. TickとAI Decision

Minecraftの20 TPSとAI Decision Rateを分離する。

例：

```text
Minecraft: 20 TPS
AI:        5 Hz

4 ticks
  ↓
Observation
  ↓
Action
  ↓
4 ticks simulation
```

または、

```text
Minecraft: 20 TPS
AI:        10 Hz

2 ticks
  ↓
Observation
  ↓
Action
  ↓
2 ticks simulation
```

AI Decision Rateは設定値として変更可能にする。

---

# 18. Minecraft版Environment API

Python側からMinecraftの詳細を隠す。

```python
class SoccerEnvironment:

    def reset(self):
        ...

    def step(self, actions):
        ...

    def observation(self, player_id):
        ...

    def reward(self, player_id):
        ...

    def is_done(self):
        ...
```

Actionも抽象化する。

```python
class SoccerAction:
    movement
    turn
    sprint
    pass_action
    shoot
    tackle
```

---

# 19. 推奨アーキテクチャ

```text
┌──────────────────────────────────────┐
│              Minecraft               │
│                                      │
│  SoccerPlayerEntity                  │
│  SoccerBallEntity                    │
│  SoccerMatch                         │
│  SoccerPhysics                       │
│                                      │
│       Minecraft Adapter              │
└──────────────────┬───────────────────┘
                   │
             Soccer Protocol
                   │
                   ▼
┌──────────────────────────────────────┐
│               Python                 │
│                                      │
│  Gymnasium Environment               │
│       ↓                              │
│  Observation Encoder                 │
│       ↓                              │
│  PPO / IPPO                          │
│       ↓                              │
│  Action Decoder                      │
└──────────────────────────────────────┘
                   │
                   ▼
             Dataset / Model
                   │
                   ▼
                  GCP
```

---

# 20. MVP Observation

最初は以下だけにする。

```text
Self:
- relative position
- velocity
- facing direction

Ball:
- relative position
- velocity
- distance

Goal:
- relative position

Nearest teammate:
- relative position

Nearest opponent:
- relative position
```

---

# 21. MVP Action

```text
MOVE:
  forward
  backward
  left
  right

TURN:
  left
  right
  none

BALL:
  none
  kick
```

その後、

```text
PASS
SHOOT
SPRINT
TACKLE
```

を追加する。

---

# 22. MVP Reward

```text
Goal:
+1

Conceded:
-1
```

次に、

```text
Ball possession:
+small

Ball progress:
+small

Successful pass:
+small
```

を追加する。

---

# 23. 開発順

### Milestone 1

Minecraft内で、

```text
Player
Ball
Goal
```

を作る。

### Milestone 2

Ball物理を作る。

### Milestone 3

PythonからObservationを取得する。

### Milestone 4

PythonからActionを送る。

### Milestone 5

ランダムAgentで試合が成立することを確認。

### Milestone 6

ルールベースAgentを作る。

### Milestone 7

1v1 PPO。

### Milestone 8

2v2 PPO。

### Milestone 9

Self-Play。

### Milestone 10

5v5。

### Milestone 11

11v11。

---

# 24. 参考資料

- Google Research Football  
  https://github.com/google-research/football

- Unity ML-Agents  
  https://github.com/Unity-Technologies/ml-agents

- Unity ML-Agents Agent Design  
  https://unity-technologies.github.io/ml-agents/Learning-Environment-Design-Agents/

- RoboCup Soccer Simulation  
  https://ssim.robocup.org/

- Fabric Developer Documentation  
  https://docs.fabricmc.net/develop/

---

# 25. 最終方針

既存研究をそのままMinecraftへ移植するのではなく、以下を流用する。

```text
GRF
 ├─ Observation設計
 ├─ Action設計
 ├─ Scenario設計
 └─ 11v11の問題設定

ML-Agents
 ├─ Agent / Environment分離
 ├─ Reward設計
 ├─ Multi-Agent
 ├─ Self-Play
 └─ Curriculum Learning

RoboCup
 ├─ World Model
 ├─ Positioning
 ├─ Role
 ├─ Passing
 └─ Team Strategy

Minecraft
 ├─ Entity
 ├─ Collision
 ├─ Movement
 ├─ Tick
 └─ Rendering
```

これにより、

**Minecraftのゲーム環境**と**AI学習アルゴリズム**を分離できる。

特に初期実装では、画像認識を使わず、Minecraft内部状態からVector Observationを生成する方式を推奨する。

# 開発環境構築手順

# 0. 本書の位置づけ

本書は、[01_requirements.md](./01_requirements.md)・[02_system_architecture.md](./02_system_architecture.md)で確定した意思決定事項と、[03_roadmap_and_milestones.md](./03_roadmap_and_milestones.md) Milestone 0（技術検証）の作業内容を、実際にローカル開発環境を構築するための具体的な手順へ落とし込むものである。

| ID | 決定内容 | 本書での反映箇所 |
|---|---|---|
| Q-001 | Minecraftバージョンは1.20.1に固定 | 2章 |
| D-001 | Modローダーとして Fabric を採用 | 3章 |
| D-002 | 専用サーバー（Dedicated Server）で実行 | 4章 |
| D-003 | 外部AIはPythonで実装 | 5章 |
| NFR-008 | API・WebSocketはlocalhost限定 | 4.3節 |

Fabricの具体的なMod開発テンプレートは[01_requirements.md](./01_requirements.md) 10章に記載の通り**未確定**である。本書では、Fabric公式が配布する標準的なテンプレート（Fabric Example Mod / Fabric Template Mod Generator）を暫定の前提として手順を示す。テンプレート選定自体はMilestone 0の作業項目であり、選定結果が確定した時点で本書を更新する。

---

# 1. 前提となる開発マシン

- OS：Windows / macOS / Linuxのいずれか（本書のコマンド例は主にWindows PowerShellを想定し、必要に応じてbash相当のコマンドを併記する）
- ディスク空き容量：10GB以上を推奨（Minecraft本体・Fabric・Gradle依存関係・Pythonライブラリを含む）
- インターネット接続：初回のみ、依存パッケージのダウンロードに必要

---

# 2. Minecraft Java Edition のセットアップ

## 2.1 バージョン

Minecraft Javaは **1.20.1固定** とする（Q-001）。以降のマイルストーンを通じて、原則としてこのバージョンを変更しない。

## 2.2 クライアント（動作確認・観戦用）

1. [Minecraft公式サイト](https://www.minecraft.net/)からMinecraft Launcherを入手し、購入済みのMojang/Microsoftアカウントでログインする
2. Launcherの「起動構成」から新規構成を作成し、バージョンを `1.20.1` に固定する
3. Modを読み込むため、後述のFabric Loaderを同一の起動構成へインストールする（3.2節）

クライアントは、Q-005（試合可視化）で定めた「Minecraft画面での目視確認」のために使用する。AI試合の自動実行自体には必須ではないが、Milestone 0〜2の動作確認では利用する想定とする。

## 2.3 専用サーバー（Dedicated Server、実行本体）

D-002の通り、AI試合はシングルプレイ内蔵サーバーではなく専用サーバーで実行する。

1. Fabric公式の [Server JAR ダウンロードページ](https://fabricmc.net/use/server/) から、Minecraft 1.20.1向けのFabricサーバーJARを取得する
2. サーバー用ディレクトリ（例：`server/`、リポジトリ直下には配置せず開発者ローカルに置く、またはリポジトリの`.gitignore`対象とする）を作成し、JARを配置する
3. 初回起動して `eula.txt` を生成し、`eula=true` に変更する（Mojang EULA同意）
4. `server.properties` を編集し、少なくとも以下を設定する
   - `server-port` はデフォルト（25565）のままか、他プロセスと衝突しない値に変更する
   - サーバーはlocalhost以外からの接続を想定しないため、ファイアウォール等で外部公開しないことを確認する（NFR-008）

AIプレイヤーはQ-006の通り既存モブを拡張したEntityとして実装し、試合準備コマンドでサーバー側に直接生成する。Minecraftクライアントとしてログイン・接続するアカウント（いわゆるBotアカウント）ではないため、AIプレイヤーのために`online-mode`を変更する必要はない。`online-mode`は2.2節の観戦用クライアント（正規のMojang/Microsoftアカウントで接続する想定）にのみ関係する設定であり、通常はデフォルト（`online-mode=true`）のままで問題ない。非正規アカウントで観戦用クライアントを接続する場合にのみ、`online-mode=false`への変更を検討する。

---

# 3. Fabric Mod 開発環境のセットアップ

## 3.1 Java Development Kit (JDK)

Minecraft 1.20.1 / Fabricの動作には **JDK 17** 以上が必要。

```powershell
# インストール確認
java -version
```

未導入の場合は [Eclipse Temurin 17](https://adoptium.net/) 等のOpenJDKディストリビューションを導入する。

> **補足（環境構築時の実績）**：Fabric Example Mod `1.20.1` ブランチが参照する Loom バージョン（`1.17-SNAPSHOT`、2026年8月時点）は、Gradle自体の実行にJDK 21以上を要求する（Mod本体のコンパイルターゲットはJava 17のまま）。JDK 17のみでは `./gradlew build` が `Dependency requires at least JVM runtime version 21` で失敗するため、Gradle実行用にJDK 21系（例：Eclipse Temurin 21）も別途用意し、`JAVA_HOME` をJDK 21に向けて実行する（JDK 17は削除・置換せず併存させてよい）。

## 3.2 Fabric Loader（クライアント側、動作確認用）

1. [Fabric Installer](https://fabricmc.net/use/installer/) を取得する
2. インストーラーで「Client」タブを選び、Minecraftバージョン `1.20.1` を指定してインストールする
3. Minecraft Launcherの起動構成に `fabric-loader-1.20.1` が追加されていることを確認する

## 3.3 Mod開発プロジェクトの作成

暫定的にFabric公式の [Fabric Example Mod](https://github.com/FabricMC/fabric-example-mod) をテンプレートとして利用する想定とする（3章冒頭の注記を参照）。

1. `minecraft-mod/` ディレクトリをリポジトリ直下に作成する（[02_system_architecture.md](./02_system_architecture.md) 7章の推奨構成に準拠）
2. Fabric Example Modを取得し、`minecraft-mod/` 配下に配置する（`git submodule` は使わず、必要ファイルを取り込んでリポジトリ内で管理する方針とする）
3. `gradle.properties` のMinecraftバージョン・Fabric Loader・Fabric APIのバージョンを1.20.1系に合わせる
4. `settings.gradle` / `build.gradle` の `mod_id` ・パッケージ名をプロジェクト用に変更する（本書のセットアップでは `mod_id=aisoccer`、パッケージ `com.aisoccer.mod` を採用）

## 3.4 ビルド・起動確認

Gradle Wrapperが同梱されるため、Gradle自体を別途インストールする必要はない。

```powershell
cd minecraft-mod
./gradlew build
./gradlew runServer   # 専用サーバーとして起動する場合
./gradlew runClient   # クライアントでMod入りMinecraftを起動する場合
```

ビルドが成功し、サーバーまたはクライアントが起動すれば、Mod開発環境のセットアップは完了とする。

## 3.5 推奨IDE

- IntelliJ IDEA（Community可）＋ Minecraft Development プラグインを推奨する
- Gradleプロジェクトとしてインポートし、`runServer` / `runClient` のRun Configurationが自動生成されることを確認する

---

# 4. Python AI環境のセットアップ

## 4.1 Pythonバージョン

Pythonのバージョンは要件定義・システム構成のいずれにも明記がないため、本書では **Python 3.10以上** を暫定の推奨とする（Gymnasium・PyTorch等の主要ライブラリが安定してサポートする範囲）。確定事項ではないため、Milestone 0〜3の中で問題が生じた場合は変更を検討する。

```powershell
python --version
```

## 4.2 仮想環境の作成

```powershell
cd ai
python -m venv .venv
.venv\Scripts\Activate.ps1   # PowerShellの場合
```

```bash
# macOS/Linuxの場合
cd ai
python -m venv .venv
source .venv/bin/activate
```

## 4.3 依存パッケージ（暫定）

[01_requirements.md](./01_requirements.md) 11章の技術候補に基づく暫定構成。バージョン固定値は実装開始時に`requirements.txt`（またはPoetry/uv等の管理ファイル）へ切り出す。

- `requests`（PoCのREST通信、D-004）
- `websockets` または同等ライブラリ（MVP以降のWebSocket通信、D-004）
- `gymnasium`（D-009、Environment Adapterの互換インターフェース）
- `numpy`
- `torch`（RL導入以降、Milestone 4）
- `stable-baselines3`（RL導入以降、Milestone 4）
- `tensorboard`（NFR-004、学習状態の可視化）

```powershell
pip install requests websockets gymnasium numpy
```

torch / stable-baselines3 / tensorboardはMilestone 4（強化学習）着手時に追加する。

## 4.4 ディレクトリ構成

[02_system_architecture.md](./02_system_architecture.md) 7章の推奨構成に従い、`ai/` 配下に以下を作成する。

```text
ai/
├─ agents/
├─ environments/
├─ training/
├─ evaluation/
└─ models/
```

---

# 5. リポジトリ全体構成の初期化

Milestone 0〜1で以下のディレクトリを順次作成する（[02_system_architecture.md](./02_system_architecture.md) 7章）。

```text
minecraft-ai-soccer/
├─ minecraft-mod/     … 3章で作成
├─ ai/                … 4章で作成
├─ tools/
│  ├─ match_runner/
│  └─ replay/
├─ experiments/
│  └─ README.md
└─ data/
   └─ .gitkeep
```

`tools/` `experiments/` `data/` はMilestone 1以降、必要になった時点で作成する。

---

# 6. 動作確認（Milestone 0 完了条件）

[03_roadmap_and_milestones.md](./03_roadmap_and_milestones.md) Milestone 0の完了条件は以下。

```text
Python
 ↓
MOVE
 ↓
Minecraft上のテスト用Entityが移動
```

以下は実際に実装・実行して確認済みの手順である。実装本体は`minecraft-mod/src/main/java/com/aisoccer/mod/poc/`（Minecraft側PoC REST API・外部API通知）と`ai/client/`・`ai/tools/`（Python側）を参照。挙動の詳細（実装済みエンドポイント範囲）は[05_communication_specification.md](./05_communication_specification.md) 1.2節を参照。

## 6.1 事前準備

1. Mod をビルドし、サーバーへ配置する（3.4節のビルド確認と同様。Gradle実行にはJDK 21以上、`JAVA_HOME`をそちらに向ける）

   ```powershell
   cd minecraft-mod
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.12"   # 環境に合わせて実際のJDK 21以上のパスに置き換える
   ./gradlew build
   Copy-Item build\libs\aisoccer-0.1.0.jar ..\server\mods\aisoccer-0.1.0.jar -Force
   ```

   **注意**：`JAVA_HOME`は`java.exe`が入っている`bin`フォルダの**親**（JDKインストールのルート）を指す。誤って末尾に`\bin`を付けると`JAVA_HOME is set to an invalid directory`エラーになる（3.1節補足のトラブルシューティングも参照）。<br>
   `[Environment]::GetEnvironmentVariable("JAVA_HOME","Machine")`で確認できるマシン全体の設定が既にJDK 21以上を指している場合、上記の`$env:JAVA_HOME`設定は不要なこともある。

2. Python仮想環境に `requests` が入っていることを確認する（4.3節、`ai/requirements.txt` に含まれる）

## 6.2 「Minecraftから外部APIへの通信」の確認（D-004関連）

Mod起動時・Action適用時に、Minecraft側から外部APIへ非同期でイベント通知（HTTP POST）を送る実装（`ExternalApiNotifier`）を検証する。

1. 先に外部APIのスタブを起動しておく（`http://127.0.0.1:8765` で待ち受け）

   ```powershell
   ai\.venv\Scripts\python.exe ai\tools\event_listener.py
   ```

2. 別ターミナルでFabricサーバーを起動する

   ```powershell
   cd server
   java -jar fabric-server-launch.jar nogui
   ```

3. サーバーログに以下が出ることを確認する（`server/logs/latest.log`）

   ```text
   [aisoccer] Spawned test entity 'test-entity' at ...
   [aisoccer] PoC REST API listening on http://127.0.0.1:25566 (localhost only)
   [aisoccer] External API notify 'server_started' -> HTTP 200
   ```

   `event_listener.py` を起動する前にサーバーを起動すると、`server_started`通知は`ConnectException`で失敗する（試合進行は止めない設計、5章参照）。その場合は`event_listener.py`を先に起動してから再度サーバーを起動し直せば成功する。

## 6.3 「PythonからMinecraftへの通信」＋ MOVE 確認（Milestone 0完了条件本体）

サーバー起動後、Python側から検証スクリプトを実行する。

```powershell
ai\.venv\Scripts\python.exe ai\client\move_demo.py --dx 6 --dz 3
```

期待される出力（実行例。座標・tick・レイテンシは環境により変動する）：

```text
[1/4] GET /api/v1/health -> {'status': 'ok', 'tick': 190}
[2/4] GET state: tick=190 position=[-33.5, 72.0, 344.58]
[3/4] POST MOVE_TO target=(-27.50, 347.58)
       accepted=True applied_tick=190
[4/4] Polling state until the entity reaches the target or timeout...
       tick=201 position=[-33.41, 73.0, 344.77] is_moving=True moved_dist=0.21
       ...
OK: test entity moved from (-33.50, 344.58) to (-30.21, 345.86)

Measuring round-trip latency over 20 GET+POST cycles (rough T_ai estimate, ...)...
  min=2.0ms avg=18.9ms max=32.2ms (GET state + POST action, 20 samples)
```

`OK: test entity moved ...` が出力されれば、Milestone 0の完了条件（Python → MOVE → テスト用Entityが移動）が成立している。あわせて `server/logs/latest.log` に

```text
[aisoccer] moveTo(...) groundY=... from=... pathFound=true
[aisoccer] External API notify 'action_applied' -> HTTP 200
```

が出力され、Action送信のたびにMinecraft側から外部APIへも通知が飛んでいることを確認できる。

最終確認としてMinecraftクライアントで同じワールドに接続し（2.2節）、名前タグ「AISoccerTestEntity」のヒツジがスポーン地点付近を移動する様子を目視することを推奨する（Q-005の目視確認方針）。ただし後述の通りプレイヤー接続は`move_demo.py`の動作自体には不要なため、目視確認は任意のタイミングで行ってよい。

補足1（テスト用Entityは徘徊しない）：テスト用Entityはスポーン時に標準AI（徘徊・パニック等の全ゴールセレクタ）を無効化しているため、`MOVE_TO`/`STOP`で明示的に指示しない限り座標は一切変化しない。そのため`move_demo.py`をサーバー起動から時間を空けて実行しても、開始位置は常にスポーン地点と一致する（テストの再現性確保のための意図的な仕様。実装は`TestEntityManager#disableVanillaAiGoals`）。

補足2（プレイヤー接続なしでも動作する）：Minecraft（Java版）はAFKファーム対策として、プレイヤーが誰もいない間はスポーンチャンクを「ロード」はしても「tick」しない（Entityの物理・AI・パスファインディングが一切進行しない）仕様がある。これを回避するため、Mod起動時に`/forceload`コマンドと同じ仕組み（`ServerLevel#setChunkForced`）でテスト用Entity周辺のチャンクを明示的に強制ロードしている（`TestEntityManager#forceLoadArea`、サーバー停止時に解除）。そのため本節の検証はMinecraftクライアントを一切接続しなくても実行できる。

補足3（既知の制約）：移動先の地形（崖・急斜面など、現在地から大きく高度が下がる方向）によってはパスファインディングが目標手前で止まることがある（`pathFound=true`が返るのに`is_moving`が`True`のまま座標が変化しなくなる）。これはこのPoC実装の既知の制約であり、`moved_dist`が0より大きく増えていれば「Entityが移動した」というMilestone 0の完了条件としては十分である。再現時は`--dx`/`--dz`を小さくする、または別方向を試すこと。

## 6.4 `localhost`限定の確認（NFR-008）

PoC HTTP APIはループバックアドレスのみにバインドされる（`InetAddress.getLoopbackAddress()`）。以下で確認できる。

```powershell
Get-NetTCPConnection -State Listen | Where-Object { $_.LocalPort -eq 25566 }
# LocalAddress が 127.0.0.1 であり、0.0.0.0 ではないことを確認する
```

## 6.5 まとめ

環境構築後、最低限以下を確認する。

1. Fabricサーバーが起動し、Mod読み込みログにエラーが出ないこと
2. Mod側に実装したHTTPエンドポイント（PoC、D-004）に対し、Python側から `requests` でリクエストが通ること（6.3節）
3. Python側から送信したMOVE相当のコマンドで、Minecraft上のテスト用Entityが実際に移動すること（6.3節）
4. Minecraft側から外部APIへの送信が行われること（6.2節）
5. 通信は `localhost` に限定されており、外部ネットワークから到達できないこと（NFR-008、6.4節）

これらが満たされた時点でMilestone 0は完了とし、Milestone 1（サッカーシミュレーション基盤）へ進む。

---

# 7. トラブルシューティング（暫定）

| 症状 | 想定原因 | 対応 |
|---|---|---|
| `./gradlew build` が失敗する | JDKバージョン不一致 | 3.1節の通り、コンパイルはJDK 17、Gradle実行はJDK 21以上が必要になり得るため、`java -version` と `JAVA_HOME` を確認する |
| `./gradlew build` が `Dependency requires at least JVM runtime version 21` で失敗する | GradleがJDK 17で実行されている（Loomのバージョンが21以上を要求） | JDK 21以上を用意し、`JAVA_HOME` をJDK 21に向けて再実行する（3.1節補足を参照） |
| `./gradlew build` が `JAVA_HOME is set to an invalid directory: ...\bin` で失敗する | `JAVA_HOME`の末尾に`\bin`を含めて設定してしまっている | `JAVA_HOME`は`bin`フォルダの親（JDKルート）を指す必要がある。`$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.12"`のように`\bin`なしで設定し直す（6.1節） |
| クライアントでModが読み込まれない | Fabric Loaderのバージョン不一致 | Fabric Installerで1.20.1向けを再インストールする |
| 観戦用クライアントがサーバーに接続できない | 非正規アカウントで接続しているのに`online-mode=true`のまま | 正規アカウントで接続するか、検証目的に限り`server.properties`の`online-mode=false`への変更を検討する |
| AIプレイヤー用Entityが試合準備コマンドで生成されない | Mod側の生成処理の実装不備・コマンド構文誤り | サーバーログのエラーを確認する（クライアント接続やアカウント設定とは無関係） |
| Python側からAPIに到達できない | サーバー起動前にリクエストしている／ポート不一致 | サーバーログで`PoC REST API listening on http://127.0.0.1:<port>`を確認し、`move_demo.py --base-url`をそのポートに合わせる（デフォルト25566） |
| `move_demo.py`が`Test entity not found`で失敗する | サーバー起動直後でMod初期化が終わっていない、または`player_id`不一致 | 数秒待って再実行する。`player_id`は`test-entity`固定（6.3節） |
| `server_started`の外部API通知が`ConnectException`で失敗する | `ai/tools/event_listener.py`をMinecraftサーバーより後に起動した | 通信断時も試合進行は止めない設計（5章）なので実害はない。通知自体を確認したい場合は`event_listener.py`を先に起動してからサーバーを再起動する |
| テスト用Entity（ヒツジ）が目標手前で移動を止める | 地形（崖・急斜面など）がパスファインディングを妨げている | Milestone 0 PoCの既知の制約（6.3節補足3）。`moved_dist`が増えていればMOVE自体は成立している |
| `move_demo.py`実行中、`accepted=true`・`pathFound=true`は返るのに`moved_dist`が常に`0.00`のまま座標が一切変化しない（`is_moving=True`のまま数十秒経過） | プレイヤーが誰もサーバーに接続しておらず、テスト用Entityのいるチャンクが「ロードのみでtickしない」状態だった（対応済み） | 2026-08時点で`TestEntityManager`にforceload相当のチャンク強制ロードを実装済み（6.3節補足2）。この症状が再発する場合は、使用しているMod jarが最新ビルドか（`./gradlew build`→`server/mods/`へのコピー漏れがないか）を確認する |

本章は暫定であり、Milestone 0の実施結果に応じて更新する。

---

# 8. 未決定事項

- Fabric Mod開発テンプレートの最終選定（[01_requirements.md](./01_requirements.md) 10章）
- Pythonバージョン・依存パッケージ管理ツール（pip / Poetry / uv等）の最終決定
- サーバー用ディレクトリ（`server/`等）をリポジトリにどう含めるか（`.gitignore`対象か、セットアップスクリプトで生成するか）

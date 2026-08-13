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

環境構築後、最低限以下を確認する。

1. Fabricサーバーが起動し、Mod読み込みログにエラーが出ないこと
2. Mod側に実装した最小限のHTTPエンドポイント（PoC、D-004）に対し、Python側から `requests` でリクエストが通ること
3. Python側から送信したMOVE相当のコマンドで、Minecraft上のテスト用Entityが実際に移動すること
4. 通信は `localhost` に限定されており、外部ネットワークから到達できないこと（NFR-008）

これらが満たされた時点でMilestone 0は完了とし、Milestone 1（サッカーシミュレーション基盤）へ進む。

---

# 7. トラブルシューティング（暫定）

| 症状 | 想定原因 | 対応 |
|---|---|---|
| `./gradlew build` が失敗する | JDKバージョン不一致 | 3.1節の通り、コンパイルはJDK 17、Gradle実行はJDK 21以上が必要になり得るため、`java -version` と `JAVA_HOME` を確認する |
| `./gradlew build` が `Dependency requires at least JVM runtime version 21` で失敗する | GradleがJDK 17で実行されている（Loomのバージョンが21以上を要求） | JDK 21以上を用意し、`JAVA_HOME` をJDK 21に向けて再実行する（3.1節補足を参照） |
| クライアントでModが読み込まれない | Fabric Loaderのバージョン不一致 | Fabric Installerで1.20.1向けを再インストールする |
| 観戦用クライアントがサーバーに接続できない | 非正規アカウントで接続しているのに`online-mode=true`のまま | 正規アカウントで接続するか、検証目的に限り`server.properties`の`online-mode=false`への変更を検討する |
| AIプレイヤー用Entityが試合準備コマンドで生成されない | Mod側の生成処理の実装不備・コマンド構文誤り | サーバーログのエラーを確認する（クライアント接続やアカウント設定とは無関係） |
| Python側からAPIに到達できない | サーバー起動前にリクエストしている／ポート不一致 | サーバーログでリッスンポートを確認し、Python側の接続先と一致させる |

本章は暫定であり、Milestone 0の実施結果に応じて更新する。

---

# 8. 未決定事項

- Fabric Mod開発テンプレートの最終選定（[01_requirements.md](./01_requirements.md) 10章）
- Pythonバージョン・依存パッケージ管理ツール（pip / Poetry / uv等）の最終決定
- サーバー用ディレクトリ（`server/`等）をリポジトリにどう含めるか（`.gitignore`対象か、セットアップスクリプトで生成するか）

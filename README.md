# Minecraft AI Soccer Simulation

Minecraft Java Editionをシミュレーション環境として利用し、AIプレイヤー／AIチームによるサッカーを実現するプロジェクト。

## ドキュメント

- [要件定義](./docs/01_requirements.md)
- [システム構成案](./docs/02_system_architecture.md)
- [ロードマップ・開発サイクル](./docs/03_roadmap_and_milestones.md)
- [開発環境構築手順](./docs/04_development_environment_setup.md)
- [通信仕様書](./docs/05_communication_specification.md)

## 参考資料

- [参考資料ガイド](./references/README.md)
- [Observation / Action 学習設計リファレンス](./references/minecraft_ai_soccer_learning_design.md)

設計や要件の検討時は、docs配下の正式ドキュメントに加えてreferences配下の参考資料も参照する。特にObservation、Action、Reward、Environment API、Multi-Agent設計を検討する際は、参考資料を起点に比較検討する。

## 基本方針

- Minecraftは物理・ワールド・可視化を担うシミュレーション環境とする。
- AIの意思決定・学習処理はMinecraft外部のPython環境を中心に実装する。
- 初期段階では内部ゲーム状態を構造化データとしてAIへ提供し、画像認識は後段の拡張とする。
- LLMは低レベル操作ではなく、将来的な戦術・監督レイヤーに利用する。
- まず1vs1で成立させ、その後2vs2、5vs5、11vs11へ段階的に拡張する。

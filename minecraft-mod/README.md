# AI Soccer Mod

Minecraft AI Soccer Simulationプロジェクト用のFabric Modです。
[Fabric Example Mod](https://github.com/FabricMC/fabric-example-mod)（1.20.1ブランチ）をベースに作成しています。
詳細は[../docs/04_development_environment_setup.md](../docs/04_development_environment_setup.md)を参照してください。

## Setup

```powershell
cd minecraft-mod
./gradlew build
./gradlew runServer   # 専用サーバーとして起動する場合
./gradlew runClient   # クライアントでMod入りMinecraftを起動する場合
```

IDEのセットアップ手順は[Fabric Documentation](https://docs.fabricmc.net/develop/getting-started/creating-a-project#setting-up)を参照してください。

## License

テンプレート由来部分はCC0ライセンスです。

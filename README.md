# Mortal Kombat 4 Recomp — Android App

Código do aplicativo Android (`arm64-v8a`) para **Mortal Kombat 4 Recomp (PSXRecomp)**.

## Estrutura
- `apk/` — Manifesto, fontes Java (`LauncherActivity`, `MK4Activity`, `SDL3`), ícones adaptativos, tela título HTML5/WebView, áudio e assets de runtime (`game.toml`, `openbios.bin`, `mods/`).
- `jniLibs/arm64-v8a/libMMK4RECOMP.so` — Biblioteca nativa recompilada para `arm64-v8a`.
- `build_apk.sh` — Script de compilação e assinatura do APK usando `aapt2`, `javac`, `d8`, `zipalign` e `apksigner`.
- `.github/workflows/build-release.yml` — Workflow do GitHub Actions para compilar, validar, fazer upload do artefato e publicar automaticamente a Release.

## Compilação local
```bash
chmod +x build_apk.sh
./build_apk.sh
```

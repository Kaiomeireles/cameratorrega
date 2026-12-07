# cameratorrega — Motor de aferição óptica da Torre GA Vision

Laboratório e motor de aferição óptica para a câmera EMEET SmartCam S600. O motor (JVM puro) será integrado
ao GA Vision como biblioteca; o app Android deste repositório é só laboratório de validação.

**Estado:** em desenvolvimento. Nenhuma medida foi validada fisicamente. Ver `HARDWARE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Executar
```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew build
```
Requer JDK 21. Privacidade: processamento 100% local; nenhuma imagem ou medida sai do dispositivo.

# Contribuindo

- Fluxo: `feature/*`, `fix/*`, `refactor/*` saem de `develop`; `release/*` sai de `develop` para `main`;
  `hotfix/*` sai de `main` e volta para `main` e `develop`. Merge com `--no-ff`. Sem force push.
- Commits: [Conventional Commits](https://www.conventionalcommits.org/) (`feat(camera): ...`), um assunto por commit.
- Antes do PR: `./gradlew build` (JDK 21) deve passar — compila, testa, roda ktlint e detekt. `./gradlew ktlintFormat` corrige estilo.
- O motor (`core`, `calibration`, `optical`, `tracking`, `measurement`) não pode importar Android.
- Sem constantes mágicas espalhadas: limites vão para objetos de configuração nomeados.
- Nunca commitar imagens de rosto, sessões de captura ou medidas de pessoas (LGPD). Ver `.gitignore`.
- Toda mudança em fórmula atualiza `MEASUREMENTS.md` e ganha teste.

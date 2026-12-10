# Plano técnico: distribuição desktop do CSV2DMLI (Tauri 2 + GitHub)

- **Status**: PLANEJAMENTO (nada implementado)
- **Data**: 10/12/2026
- **Base**: branch `feat/tablet-paineis-voltar`, commit `91c2baa`

Análise feita a partir do repositório: os dois workflows, `src-tauri/`, os scripts de build, o service worker, a tela **Recursos** e a tela **Versão e novidades**. A documentação oficial do Tauri e do GitHub não foi consultada durante a análise. Por isso, os itens marcados com ⚠ são preços e regras que mudam com frequência e devem ser conferidos antes de virarem decisão.

---

## 1. Diagnóstico da implementação atual

| Aspecto | Situação encontrada |
|---|---|
| **Versão do Tauri** | **Tauri 2**: `tauri 2.11.2`, `tauri-build 2.6.2`, `@tauri-apps/cli ^2.11.2`, `@tauri-apps/api ^2.11.0` |
| **Plugins** | `dialog`, `fs` e `log` (este só em debug). **Não há** `updater`, `process` nem `opener` |
| **Config** | `src-tauri/tauri.conf.json`: `productName: CSV2DMLI`, `identifier: br.com.csv2dmli.dicionario`, `version: 0.1.0` |
| **Bundle** | `targets: "all"`; ícones `.ico`, `.icns` e `.png` já existem |
| **Builds existentes** | Só locais em Windows: `target/release/bundle/msi/CSV2DMLI_0.1.0_x64_en-US.msi` (14,8 MB) e `nsis/CSV2DMLI_0.1.0_x64-setup.exe` (13,8 MB) |
| **Frontend no desktop** | **Incorporado** ao binário. `beforeBuildCommand` roda `scripts/prepare-frontend-dist.mjs`, que copia os arquivos para `dist-desktop/`. Não depende de conteúdo remoto |
| **Camada de plataforma** | `packages/platform/` com `TauriPlatform`, que grava pelo `plugin:fs` com diálogo nativo e usa a versão web como reserva, e `BrowserPlatform` |
| **Versão na interface** | `scripts/gerar-versao.mjs` lê `tauri.conf.json` e gera `static/versao.js` (versão, commit e data). A tela **Sobre** combina isso com `docs/<idioma>/novidades.md` (uma seção `## <versão>` por versão) |
| **CI/CD** | `pages.yml` publica a cada push em `main`. `android-template.yml` compila os templates e **commita os binários** em `vendor/android/` |
| **Tags e Releases** | Nenhuma tag; nenhuma Release |
| **Assinatura e atualização** | Nada configurado |

### Problemas e divergências encontrados

1. **A versão está em três lugares e eles já divergem.** `package.json` está em `1.0.0`, enquanto `tauri.conf.json` e `Cargo.toml` estão em `0.1.0`.
2. **A lista de arquivos copiados existe duas vezes e já divergiu.** `pages.yml` e `prepare-frontend-dist.mjs` mantêm listas separadas.
   - O desktop **não recebe** `concepticon-cldf/*.csv`, `sw.js` nem `manifest.json`. Se o Concepticon for usado pelo app, o desktop está incompleto; vale verificar.
   - Como `sw.js` não vai para o desktop, o `register('sw.js')` falha sem aviso no Tauri. Por acaso isso é bom: o service worker serve o `index.html` primeiro do cache, o que impediria que uma atualização do app aparecesse. Mas o app depende desse acaso. O registro deveria ser pulado explicitamente quando o app roda no Tauri.
3. **`bundle.targets: "all"`** gera MSI e NSIS no Windows e `.deb`, `.rpm` e AppImage no Linux. O MSI também **não aceita versões beta** como `0.2.0-beta.1`, porque o WiX só aceita sufixos numéricos.
4. **Os metadados ainda são os do modelo inicial**: em `Cargo.toml`, `name = "app"`, `description = "A Tauri App"` e `authors = ["you"]`. Faltam `publisher`, `copyright`, `homepage` e `license` no bundle.
5. **Segurança**: `csp: null`, `withGlobalTauri: true` e a permissão `fs:allow-write-file` em `**` (todo o disco). Isso não bloqueia a distribuição, mas convém restringir antes de publicar para o público geral.
6. **Os commits do bot Android não disparam o Pages.** Pushes feitos com `GITHUB_TOKEN` não iniciam outros workflows, então o site continua com os templates antigos até o próximo push humano.
7. **Já existe uma interface de download**, mas ela é do **outro programa**, o "Programa para Tratamento de Mídias" (Python). Ela tem detecção de sistema (`detectarSistema()`), seletor Windows/Linux/código-fonte e botões "disponível em breve". O padrão visual e o código podem ser aproveitados.
8. À parte: `assets/typst/fonts/` contém **Charis** (SIL), e ela seria empacotada nos instaladores. Isso conflita com a regra de não usar fontes SIL. Fica fora deste escopo, só registro.

---

## 2. Avaliação do Tauri

- **Pode ser aproveitado como está:** a versão Tauri 2 (todo o ecossistema atual de atualizador e de `tauri-action` é para v2), o frontend embutido sem dependências remotas, a camada `platform/`, os ícones e o `gerar-versao.mjs`.
- **Precisa de ajuste:**
  - fonte única da versão;
  - formatos de bundle escolhidos por plataforma;
  - metadados do bundle;
  - uma única lista de arquivos para web e desktop;
  - pular o service worker no Tauri.
- **Falta:**
  - workflow de release;
  - `tauri-plugin-opener` (abrir links no navegador do sistema, necessário até para "baixar nova versão");
  - depois, `tauri-plugin-updater` e `tauri-plugin-process`, além da chave de assinatura do atualizador.

---

## 3. Arquitetura proposta

```mermaid
flowchart LR
  Dev[Desenvolvedor] -->|PR de release: versão + novidades.md| Main[main]
  Main -->|push| Pages[pages.yml]
  Dev -->|tag vX.Y.Z| Rel[release.yml]
  Rel --> V[validar]
  V --> B1[build Windows]
  V --> B2[build Linux]
  V -.opcional.-> B3[build macOS]
  B1 & B2 & B3 -->|assets| Draft[(Release rascunho)]
  Draft --> F[finalizar: SHA256SUMS, atestação, publicar]
  F -->|workflow_call| Pages
  Pages -->|API Releases com token, no build| JSON[releases.json no Pages]
  JSON --> UI[Interface web/PWA: área de downloads]
  JSON --> Desk[App desktop: aviso de atualização]
  Draft -->|latest.json + .sig| Upd[Atualizador Tauri, fase posterior]
```

A decisão central: **a GitHub Release é a fonte oficial dos arquivos, e o `releases.json` é publicado no Pages, no mesmo endereço da interface.** O `releases.json` é gerado **no build do Pages**, consultando a API com o `GITHUB_TOKEN`. Ele não fica commitado no repositório e o navegador do usuário não consulta a API.

---

## 4. Estratégia de versionamento

### Fonte única

- `package.json` passa a ser **a** versão.
- No Tauri 2, `tauri.conf.json` aceita `"version": "../package.json"`, o que elimina a duplicação.
- `gerar-versao.mjs` passa a ler o `package.json`.
- O `Cargo.toml` não é usado para o bundle quando o `tauri.conf.json` define a versão. Pode ficar em `0.0.0` ou ser conferido por script.
- Um script `scripts/verificar-versao.mjs` roda no CI e confere:
  - tag = `package.json`;
  - existe a seção `## X.Y.Z` em `novidades.md`;
  - os templates Android estão atualizados em relação a `android-template*/**`.

### SemVer e tags

| Canal | Tag | Release | Uso |
|---|---|---|---|
| Estável | `v0.2.0` | publicada, `latest` | público geral |
| Beta | `v0.3.0-beta.1` | publicada com `prerelease: true` | testadores |
| Desenvolvimento | sem tag | **nenhuma**: artefatos do Actions (`workflow_dispatch`), com expiração | equipe |

### Relação entre os componentes

- **Web/PWA** continua com publicação contínua em `main`, e a versão exibida é `package.json` + commit. Isso já existe.
- **Desktop** é uma "foto" de uma tag. Os dois mostram a mesma versão porque ela é aumentada no PR de release, antes da tag.
- **Templates Android** são insumos internos que vão embutidos em web e desktop. Não precisam de versão própria; ficam ligados ao commit. O CI só garante que estão atualizados no commit da tag.

### Changelog

`docs/pt-BR/novidades.md` já é a fonte das notas e continua sendo. O workflow extrai a seção da versão e a usa como texto da Release. Assim o changelog é escrito uma só vez.

---

## 5. Estratégia de distribuição

### Formatos escolhidos

| SO | Formato | Por quê | Não gerar agora |
|---|---|---|---|
| Windows x64 | **NSIS `-setup.exe`** | instala por usuário (sem admin), menor, compatível com o atualizador, aceita versão beta | MSI (exige admin, não aceita `-beta`, só serve para TI corporativa); ARM64 (o x64 roda emulado) |
| Linux x64 | **AppImage** + **`.deb`** | AppImage roda em qualquer distribuição e é o único formato Linux que o atualizador do Tauri atualiza; `.deb` cobre Ubuntu/Debian com integração ao sistema | `.rpm` (só sob demanda); ARM64 |
| macOS | **`.dmg` universal** (`universal-apple-darwin`) | um arquivo serve para Intel e Apple Silicon | `.app` solto |

Compilar o Linux em **ubuntu-22.04** dá compatibilidade com glibc mais antiga. Os requisitos mínimos a mostrar na interface:

- **Windows:** 10 ou mais recente, com WebView2 (o instalador baixa se faltar).
- **Linux:** distribuição com `libwebkit2gtk-4.1`, ou seja, Ubuntu 22.04+ ou Debian 12+.

### Armazenamento

| Opção | Veredito |
|---|---|
| **GitHub Releases** | ✅ **fonte oficial**: arquivos permanentes, até 2 GiB cada, sem cota de tráfego divulgada ⚠, links estáveis `/releases/latest/download/...` |
| Actions Artifacts | só para builds de desenvolvimento: expiram (até 90 dias), exigem login para baixar e não servem para o público |
| GitHub Pages | ❌ para binários: limite de 1 GB por site e ~100 GB/mês de tráfego ⚠, e cada deploy reenvia tudo. ✅ para o `releases.json` |

### Nomes dos arquivos

Manter os **nomes padrão do Tauri**, porque o `latest.json` do atualizador depende deles:

```
CSV2DMLI_0.2.0_x64-setup.exe        (+ .sig na fase do atualizador)
CSV2DMLI_0.2.0_amd64.AppImage       (+ .sig)
csv2dmli_0.2.0_amd64.deb
CSV2DMLI_0.2.0_universal.dmg        (experimental)
SHA256SUMS.txt
latest.json                          (fase do atualizador)
```

---

## 6. Fluxo de automação

### Organização dos workflows

```
.github/workflows/
  pages.yml             # + gatilho workflow_call; build chama gerar-manifesto-releases.mjs
  android-template.yml  # continua independente; no fim, aciona pages.yml
  release.yml           # NOVO: tag v* ou workflow_dispatch (canal=dev → só artefatos)
  desktop-check.yml     # NOVO, opcional: cargo check em PRs que tocam src-tauri/**
scripts/
  build-web.mjs         # NOVO: única lista de arquivos, usada pelo Pages e pelo Tauri
  verificar-versao.mjs  # NOVO
  gerar-manifesto-releases.mjs  # NOVO
```

**Workflows separados por produto**, não um fluxo central. O Android gera insumos sempre que um caminho específico muda; o desktop gera produtos quando há tag. São ciclos de vida diferentes, e juntá-los só complicaria. O ponto de encontro é o `pages.yml`, que vira reutilizável (`workflow_call`).

### `release.yml`, de forma conceitual

```yaml
on:
  push: { tags: ['v*'] }
  workflow_dispatch: { inputs: { canal: { type: choice, options: [dev] } } }
permissions: { contents: read }          # padrão mínimo; só os jobs que precisam ganham write

jobs:
  validar:    # ubuntu: verificar-versao, verificar-i18n, npm test
  build:
    needs: validar
    environment: release                  # segredos de assinatura + aprovação manual opcional
    permissions: { contents: write }
    strategy:
      fail-fast: true
      matrix:
        include:
          - { os: windows-latest, args: '--bundles nsis' }
          - { os: ubuntu-22.04,   args: '--bundles appimage,deb' }
          # - { os: macos-latest, args: '--target universal-apple-darwin --bundles dmg' }
    steps:
      # checkout, setup-node, rust stable (+ targets mac), Swatinem/rust-cache
      # Linux: apt libwebkit2gtk-4.1-dev libayatana-appindicator3-dev librsvg2-dev patchelf
      # npm ci
      # tauri-apps/tauri-action (com releaseDraft: true, prerelease: tag contém '-')
      #   canal=dev → upload-artifact em vez de release
  finalizar:
    needs: build
    # gera SHA256SUMS, actions/attest-build-provenance, corpo = seção do novidades.md,
    # gh release edit --draft=false
  pages:
    needs: finalizar
    uses: ./.github/workflows/pages.yml   # redeploy com o novo releases.json
```

### Melhorias em relação a um fluxo linear "tag → build → publica"

- **A tag vem depois do merge do PR de release.** Assim, a versão no código, o `novidades.md` e os templates Android já estão em `main` quando o build começa.
- **A Release nasce como rascunho** e só é publicada depois que **todas** as plataformas compilarem. Isso evita uma Release só com Windows, por exemplo. Combina com as *immutable releases* do GitHub, que convém ativar.
- **Chamar o Pages com `workflow_call`, e não pelo evento `release: published`.** Releases criadas pelo `GITHUB_TOKEN` não disparam outros workflows. O mesmo motivo explica o problema 6: no `android-template.yml`, terminar com `gh workflow run pages.yml`, porque `workflow_dispatch` é a exceção que funciona com o token.
- **Proteger tags `v*`** com regras do repositório (rulesets), para que só mantenedores possam criá-las.

### Fluxo de publicação, passo a passo

1. PR de release: aumentar a versão no `package.json` e escrever a seção `## X.Y.Z (data)` em `docs/pt-BR/novidades.md`.
2. Merge em `main` → o Pages publica a web com o novo número de versão.
3. Se `android-template*/**` mudou, esperar o commit do bot com os templates atualizados.
4. Criar a tag `vX.Y.Z` no commit de `main` (mantenedor).
5. `release.yml`: validar → compilar Windows e Linux (macOS opcional) → Release em rascunho.
6. `finalizar`: SHA256SUMS, atestação, notas tiradas do `novidades.md`, publicar a Release.
7. `pages.yml` (via `workflow_call`): regenerar o `releases.json` e publicar.
8. A interface passa a mostrar a nova versão e os downloads; o desktop instalado avisa sobre a atualização.

---

## 7. Experiência na interface

### Onde fica

Em **Recursos › Início**, uma seção nova **"Use o CSV2DMLI"** com três cartões:

1. **Web**: "você está aqui".
2. **Instalar como app (PWA)**: botão via `beforeinstallprompt`, que ainda não é tratado no código; no Safari e no iOS, instruções manuais.
3. **Programa para computador**: botão principal para o sistema detectado, com a versão, a data e o tamanho.

O link "Outros sistemas e versões" abre uma tela nova, **Recursos › Desktop**, que reaproveita o seletor segmentado e o `detectarSistema()` da tela de preparação. Hoje o macOS cai em `fonte`; isso precisa de um caso próprio.

Na tela de detalhes:

- versão, data e canal (selo **Estável** ou **Beta**);
- tabela de arquivos: formato, arquitetura, tamanho, SHA-256 com botão de copiar;
- requisitos mínimos e instruções de instalação, aproveitando a nota existente "O Windows protegeu o computador…";
- novidades (o mesmo `novidades.md`);
- "Versões anteriores", com link para cada Release;
- link para a página de Releases como alternativa caso o `releases.json` falhe.

Quando o app roda **no próprio Tauri**:

- esconder os cartões de PWA e de download;
- mostrar "Você usa a versão desktop 0.2.0 · disponível 0.3.0 → Baixar".

A tela **Sobre** já mostra a versão em uso. Ela ganha também "Mais recente: X".

Todo texto novo passa pelo `_t()` com `en.js` e `es.js`; o `verificar-i18n` já roda no CI.

### Por que `releases.json` no Pages, e não a API do navegador

| | API do GitHub chamada pelo navegador | JSON commitado no repo | **JSON gerado no build do Pages** |
|---|---|---|---|
| Limite de requisições | 60/h por IP sem login, um problema em salas e laboratórios | — | o build usa o token, e o usuário não consulta nada |
| Funciona offline e no PWA | não | sim | sim (service worker com rede primeiro para este arquivo) |
| Commits automáticos | — | sim, e geram ruído e conflitos | não |
| Atualização | instantânea | depende do bot | a cada release e a cada deploy |
| CORS | ok | ok | mesmo endereço do site; o Pages também envia `Access-Control-Allow-Origin: *` para o desktop |

### Exemplo de `releases.json`

O GitHub já informa o `digest` SHA-256 de cada arquivo na API ⚠.

```json
{
  "esquema": 1,
  "geradoEm": "2026-12-10T14:00:00Z",
  "paginaReleases": "https://github.com/JacsDevs/CSV2DMLI/releases",
  "produtos": {
    "csv2dmli": {
      "canais": {
        "estavel": {
          "versao": "0.2.0",
          "data": "2026-12-09T18:22:00Z",
          "url": "https://github.com/JacsDevs/CSV2DMLI/releases/tag/v0.2.0",
          "arquivos": [
            { "so": "windows", "arq": "x64", "formato": "nsis",
              "nome": "CSV2DMLI_0.2.0_x64-setup.exe",
              "url": "https://github.com/JacsDevs/CSV2DMLI/releases/download/v0.2.0/CSV2DMLI_0.2.0_x64-setup.exe",
              "tamanho": 14100000, "sha256": "…" },
            { "so": "linux", "arq": "x64", "formato": "appimage", "nome": "…", "url": "…", "tamanho": 0, "sha256": "…" },
            { "so": "linux", "arq": "x64", "formato": "deb", "nome": "…", "url": "…", "tamanho": 0, "sha256": "…" }
          ]
        },
        "beta": null
      },
      "historico": [
        { "versao": "0.2.0", "canal": "estavel", "data": "…", "url": "…" },
        { "versao": "0.1.0", "canal": "estavel", "data": "…", "url": "…" }
      ]
    },
    "preparacao": { "canais": { "estavel": null } }
  }
}
```

A chave `produtos` deixa espaço para o Programa de Tratamento de Mídias usar a mesma estrutura no futuro.

---

## 8. Estratégia de atualização

| | **A: manual assistida** | **B: automática (`tauri-plugin-updater`)** |
|---|---|---|
| Dependências | `tauri-plugin-opener` | `updater` + `process`, `createUpdaterArtifacts: true`, `pubkey` no config |
| Infraestrutura | o `releases.json`, que já existirá | par de chaves do atualizador, segredos no CI, `latest.json` na Release (o `tauri-action` gera) |
| Cobertura | todos os formatos | NSIS, AppImage e `.app`; **`.deb` não se atualiza** |
| Riscos | baixos | **perder a chave privada impede atualizar** quem já instalou; um bug no atualizador exige atualização manual |
| Custo | grátis | grátis (a assinatura do atualizador não é a assinatura do sistema) |

Para o canal beta no atualizador: o endereço `releases/latest/download/latest.json` ignora pré-releases. A saída é publicar `updater/estavel.json` e `updater/beta.json` no Pages, gerados a partir dos `latest.json` das Releases.

```mermaid
sequenceDiagram
  participant App as App desktop
  participant P as Pages (releases.json / updater/*.json)
  participant R as GitHub Releases
  App->>P: ao abrir (no máx. 1x/dia) busca a versão mais recente
  alt Fase A
    P-->>App: versao 0.3.0 > 0.2.0
    App->>App: aviso discreto "Nova versão disponível"
    App->>R: usuário clica → abre o navegador na página do instalador (opener)
  else Fase B
    App->>R: baixa o instalador + .sig
    App->>App: verifica a assinatura com a pubkey embutida
    App->>App: instala (NSIS passivo) e reinicia (plugin-process)
  end
```

**Recomendação:** começar pela **A**, que serve também como plano B para sempre: quem instalou uma versão sem o atualizador só sai dela manualmente. Depois, implantar a **B**. Gerar o par de chaves e embutir a `pubkey` já na primeira versão pública com o plugin, e guardar a chave privada em **dois** lugares (segredo do `environment` e um cofre offline).

---

## 9. Segurança e custos

### Dois tipos de assinatura

- **Assinatura do atualizador Tauri** (`tauri signer`, Ed25519/minisign): garante ao **app** que a atualização veio de vocês. É **grátis**, obrigatória para a estratégia B, e **não** remove avisos do sistema.
- **Assinatura de código do sistema** (Authenticode no Windows, Developer ID no macOS): garante ao **sistema operacional** quem publicou. É paga e reduz ou elimina os avisos do SmartScreen e do Gatekeeper.

### Grátis

- Actions em repositório **público**: runners padrão (inclusive Windows e macOS) sem custo ⚠. Falta confirmar se o repositório é público; o Pages no plano gratuito sugere que sim.
- Releases, `SHA256SUMS.txt` e atestação de origem do build (`actions/attest-build-provenance`, que pode ser verificada com `gh attestation verify`).
- `environment` com aprovação manual, regras para tags, segredos.
- Fixar as versões das actions por SHA, `permissions` mínimas por job e Dependabot para actions e Cargo.
- **SignPath Foundation**: assinatura Authenticode grátis para projetos open source, mediante aprovação ⚠.

### Pago ⚠ (valores aproximados, confirmar)

| Item | Custo | Observação |
|---|---|---|
| Certificado Windows OV | ~US$ 200–500/ano | hoje exige chave em HSM ou nuvem; a reputação no SmartScreen ainda se acumula com o tempo |
| Azure Artifact Signing (antigo Trusted Signing) | ~US$ 10/mês | **verificar se uma instituição brasileira é elegível** |
| Apple Developer Program | US$ 99/ano | organização exige D-U-N-S (o Museu Goeldi como titular?) |
| Repositório privado | 2.000 min/mês grátis; Windows conta em dobro e macOS **10×** | um release completo com macOS pode consumir centenas de minutos equivalentes |

### Para evitar publicar build incompleto

- Release em rascunho, publicada só com `needs:` de todas as plataformas.
- A tag só passa se a versão bater.
- Builds de desenvolvimento nunca viram Release.
- Pré-release marcada automaticamente pelo sufixo `-`.

---

## 10. Viabilidade do macOS

- **É viável tecnicamente**: runners `macos-latest` (Apple Silicon) e o alvo `universal-apple-darwin` no Tauri 2.
- **Sem conta Apple**, só com assinatura ad-hoc: funciona para **testes**. No macOS 15+, porém, o usuário precisa ir a *Ajustes › Privacidade e Segurança › Abrir mesmo assim*, ou rodar `xattr -cr`, e às vezes vê "o app está danificado". **Não é aceitável para o público geral.**
- **Para distribuição de verdade**: Developer ID + notarização (`notarytool`). O `tauri-action` aceita as variáveis `APPLE_CERTIFICATE`, `APPLE_ID`, etc. Custa US$ 99/ano e exige renovar o certificado.
- **Recomendação:** o macOS entra como **beta experimental, sem assinatura**, com um aviso claro na interface. A versão estável fica condicionada a decidirem pagar a conta Apple.

---

## 11. Plano de implementação por etapas

| Fase | Entrega | Depende de | Resultado |
|---|---|---|---|
| **0. Arrumação** | versão única no `package.json`; `build-web.mjs` como lista única (corrige o Concepticon no desktop); pular o service worker no Tauri; metadados do bundle; `verificar-versao.mjs` | — | web e desktop idênticos e com o mesmo número de versão |
| **1. Release Windows + Linux** | `release.yml` (NSIS, AppImage, `.deb`), rascunho → publicação, SHA256SUMS, atestação, notas tiradas do `novidades.md`; `android-template.yml` aciona o Pages; regras para tags | 0 | primeira Release `v0.2.0` |
| **2. Downloads na interface** | `gerar-manifesto-releases.mjs` no `pages.yml` (+ `workflow_call`); seção "Use o CSV2DMLI" e tela Desktop; PWA via `beforeinstallprompt` | 1 | links atualizados sozinhos a cada release |
| **3. Aviso de atualização (A)** | `plugin-opener`; checagem do `releases.json` no desktop | 2 | quem usa o desktop fica sabendo das novas versões |
| **4. Atualizador (B)** | par de chaves, `updater` + `process`, `createUpdaterArtifacts`, `updater/{estavel,beta}.json` | 1, 3 | atualização com um clique (NSIS e AppImage) |
| **5. Confiança** | Authenticode (SignPath ou outra opção); macOS beta → assinado, se houver orçamento; restringir CSP e permissões de `fs` | decisão de custo | menos avisos do sistema |
| **6. Opcional** | ARM64 (runners `ubuntu-24.04-arm` e `windows-11-arm`), `.rpm`, winget/Flathub | demanda | alcance maior |

---

## Recomendação final

**Arquitetura:**

- **Tauri 2** como já está, com ajustes pequenos.
- **GitHub Releases** como fonte oficial dos instaladores: NSIS no Windows, AppImage + `.deb` no Linux, e macOS só como beta experimental.
- Um **`release.yml` disparado por tag `vX.Y.Z`**, que compila em rascunho e publica só quando tudo passa.
- Um **`releases.json` gerado no build do Pages** a partir da API autenticada, consumido pela interface web/PWA e pelo app desktop.
- **Versão única no `package.json`**, com **`novidades.md` como changelog único**.

**Por quê:**

- Aproveita o que já funciona: `gerar-versao.mjs`, a tela Sobre/novidades, a tela de download e a detecção de sistema do Recursos, a camada `platform/` e o `pages.yml`.
- Não exige backend nem commits automáticos.
- Não expõe o usuário ao limite da API.
- Custa zero em repositório público.
- Deixa o atualizador automático e as assinaturas pagas como evoluções independentes.

**Primeiros passos (fase 0 e parte da 1):**

1. Apontar `tauri.conf.json → "version": "../package.json"`, acertar o `package.json` para `0.1.0` e fazer o `gerar-versao.mjs` ler o `package.json`.
2. Unificar a cópia de arquivos num `build-web.mjs` usado pelo `pages.yml` e pelo Tauri, verificando o Concepticon.
3. Não registrar o service worker quando o app roda no Tauri.
4. Escrever o `release.yml` só com Windows (NSIS) e Linux (AppImage + `.deb`), em rascunho, e testá-lo com uma tag `v0.2.0-beta.1`.

### Decisões pendentes

- **Assinatura no Windows:** uma instituição pública pode ter restrições de compra. O SignPath Foundation (grátis, exige aprovação) costuma ser o melhor ponto de partida para projeto open source.
- **macOS:** manter só como beta sem assinatura ou pagar a conta Apple (US$ 99/ano).
- **Visibilidade do repositório:** confirmar que é público (define o custo do Actions).

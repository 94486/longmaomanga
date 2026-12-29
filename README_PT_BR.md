[中文](./README.md) | [English](./README_EN.md) | [Português (Brasil)](./README_PT_BR.md) | [Русский](./README_RU.md)

# Tradutor LongMao Mangá

Aplicativo Android de tradução e leitura de mangás totalmente off-line. Detecção de balões e textos, OCR, tradução e composição tipográfica são executados no dispositivo. Não depende de serviços on-line, e o manifesto do aplicativo não solicita permissão de rede. Requer Android 7.0 (API 24) ou superior; apenas `arm64-v8a` é empacotado.

> Este projeto é um fork de [jedzqer/manga-translator-android](https://github.com/jedzqer/manga-translator-android) (Manga Translator, por [jedzqer](https://github.com/jedzqer)), adaptado para uso off-line e com interface redesenhada. O projeto original e esta versão modificada são distribuídos sob **AGPL-3.0**. Veja [Projeto original e licença](#projeto-original-e-licença).

## Documentação

- [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md): índice completo de componentes de terceiros, versões e links.
- [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md): avisos formais de terceiros e índice dos textos de licença.
- [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md): auditoria completa de conformidade open source, bloqueios de lançamento e registros de correção.
- [AGENTS.md](./AGENTS.md): restrições de desenvolvimento, guia de arquitetura e verificação.

## Recursos

- **Biblioteca de mangás**: pastas e coleções de capítulos, etiquetas, ordenação e ações em lote; importação de imagens ou diretórios de mangá, além de importar arquivos ZIP/CBZ, RAR/CBR (RAR4/RAR5), 7z/CB7 e PDF; exporta CBZ, ZIP e PDF.
- **Tradução off-line**:
  - Modelo local de detecção com dois rótulos reconhece balões de fala e textos livres; o reparo OpenCV remove a letra original e as traduções são ajustadas ao contorno dos balões.
  - OCR local PP-OCRv6 reconhece o texto de origem e o mecanismo local **VoxNexus-MT-0.6B** gera a tradução.
  - Tradução página a página, de pasta inteira, coleção ou seleção múltipla; opção de traduzir apenas balões; tradução completa. A tradução completa processa páginas em janelas dimensionadas pela memória disponível, conecta páginas adjacentes no modo webtoon e reutiliza o glossário existente.
  - As tarefas de tradução podem ser canceladas a qualquer momento. Após cancelamento, falha ou reinício do aplicativo, a tarefa nunca é retomada automaticamente; a Biblioteca mostra o cartão **Continuar última tradução** para retomar pelas páginas já salvas e traduzir apenas o que falta.
  - Os idiomas de origem correspondem aos modelos de OCR realmente incluídos: o coreano só aparece com os arquivos opcionais de OCR coreano, e o russo (sem OCR local) fica oculto. A tradução flutuante usa a mesma lista da Biblioteca.
  - O idioma de destino é escolhido nas configurações: chinês simplificado, chinês tradicional, inglês, japonês, coreano, francês, alemão, espanhol, italiano, russo e português do Brasil.
  - Verificação pós-tradução: **Verificar qualidade** na página da obra examina todas as páginas sem alterá-las e lista falhas, páginas parciais, traduções vazias, páginas não traduzidas e original alterado (com o capítulo nas coleções); tocar em um item abre a página.
- **Leitura e edição**: paginação horizontal, rolagem de webtoon, carregamento em blocos para imagens longas, zoom; balões de tradução arrastáveis e ajustáveis com retradução; adaptação automática ao fundo; aparência separada para balões normais e flutuantes; fontes personalizadas globais e layout horizontal/vertical por balão; lista de **Verificar qualidade** por obra.
- **Tradução flutuante**: após conceder permissões de sobreposição e captura de tela, traduza conteúdo de outros aplicativos e **sobreponha a tradução no lugar**. Gestos da bolha flutuante: toque sempre traduz/retraduz (mesmo com tradução já exibida), toque duplo alterna tradução/original, pressão longa abre o menu e toque durante a tradução cancela. Inclui seleção do idioma de origem flutuante (seguindo as mesmas capacidades reais de OCR da Biblioteca), modos translúcido com toque através e opaco congelado, além de configurações independentes de aparência dos balões flutuantes.
- **Interface e configurações**: cinco idiomas de interface (chinês simplificado, chinês tradicional, inglês, português do Brasil e russo); três temas (seguir sistema, claro, escuro); exibição de leitura, animação de virada de página, fonte e aparência dos balões; autoverificação e pré-aquecimento do motor off-line (**Configurações → Tradução e sobreposição**), que verifica modelos de detecção/OCR/tradução e bibliotecas nativas e pode pré-iniciar o motor; visualização e compartilhamento de logs; exportação/importação separada de backup para mangás+traduções e configurações do aplicativo.
- **Não incluído**: tradução on-line por IA, OCR on-line, tradução VL de página inteira, configuração de provedores/API de IA, prompts personalizados, verificação de atualizações on-line e tutoriais de uso.

## Primeiros passos

1. Na **Biblioteca**, toque em **Importar pasta** ou **Importar arquivo** para importar mangás; ou toque em **Nova pasta** e adicione imagens.
2. Escolha o idioma de destino em **Configurações → Tradução e sobreposição**. Na página do título, **Tradução e leitura** permite alterar o idioma de origem, o modo de leitura (paginação horizontal/rolagem de webtoon) e o layout dos balões.
3. Na página do título, toque em **Traduzir** para iniciar a tradução off-line e depois em **Começar a ler**. **Aplicar letreiramento** grava as traduções existentes nas imagens exportadas.
4. Toque em **Flutuante** na **Biblioteca**, escolha o idioma de origem e conceda a captura de tela. Use a bolha flutuante em outros aplicativos para traduzir a tela atual. O idioma padrão, o modo de exibição e os gestos podem ser alterados em **Configurações → Tradução e sobreposição → Tradução flutuante e gestos**.

## Dados e backup

- Biblioteca, caches de OCR e traduções ficam em `Android/data/com.longmaomanga.manga/files/manga_library/`:
  - `*.json`: resultados de tradução por página (dados do usuário; não são invalidados por mudança de idioma, modo ou versão).
  - `*.ocr.json`: cache de OCR reconstruível.
  - `glossary.json`: glossário existente (o modo off-line apenas lê e reutiliza os termos; não extrai novos termos automaticamente); `synopsis*.json`: local de compatibilidade para sinopses, não atualizado no modo off-line.
- Em **Configurações → Dados e sobre**, exporte ou importe um backup com opções separadas:
  - Mangás e traduções: imagens dos mangás, traduções salvas, caches de OCR, glossários, preferências da biblioteca e progresso de leitura.
  - Configurações do aplicativo: preferências do aplicativo e fontes personalizadas. A versão off-line não expõe configurações de chaves de API nem de serviços on-line.

## Compilação

Requisitos: JDK 17, Android SDK Platform 37, Build Tools 37.0.0. As bibliotecas nativas e os modelos são grandes; o projeto ainda compila sem os modelos, mas detecção/OCR/tradução falharão em tempo de execução se algum arquivo necessário estiver ausente.

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

- ID do aplicativo: `com.longmaomanga.manga`; a versão é mantida em `app/build.gradle.kts`.
- APK de depuração: `app/build/outputs/apk/debug/`.
- A assinatura de release usa as propriedades Gradle `STORE_FILE`, `STORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD`; sem configuração de assinatura, a saída de release não é assinada.
- Exemplo de teste direcionado: `./gradlew :app:testDebugUnitTest --tests 'com.manga.translate.SettingsStoreTest'`.

### Modelos e bibliotecas nativas

Confirme estes recursos antes de compilar. O repositório versiona atualmente o modelo de detecção de dois rótulos, os prompts e os documentos de licença; os recursos não marcados como versionados precisam ser preparados localmente.

- `assets/models/detection/mixed-dual-s-e5_float16.tflite`: modelo de detecção YOLO26s-seg com dois rótulos (balão/texto livre), TFLite FP16, cerca de 21 MB, incluído no repositório (AGPL-3.0).
- `assets/models/voxnexus/VoxNexus-MT-0.6B-Q4_0.gguf`: modelo local de tradução VoxNexus-MT-0.6B (presente no espaço de trabalho atual, não versionado no Git); origem <https://huggingface.co/VoxNexus/VoxNexus-MT-0.6B-GGUF>; licenças em `THIRD_PARTY_LICENSES/voxnexus-mt/`.
- `app/src/main/jniLibs/arm64-v8a/`: CLI/mecanismo VoxNexus e bibliotecas nativas llama.cpp, ggml e libc++ (não versionados no Git).
- Modelos locais de OCR (não versionados no Git; baixe pelos links abaixo):
  - `assets/models/detection/ppocrv6_small_det_640_fp32.tflite`
  - `assets/models/ocr/ppocrv6_small_rec_{320,640,960}_fp32.tflite`
  - `assets/models/ocr/characters.json`
  - OCR coreano opcional: `assets/models/ocr/korean_PP-OCRv5_mobile_rec.onnx` e `korean_PP-OCRv5_mobile_rec_dict.txt` (não incluídos no pacote atual; adicione para habilitar texto de origem em coreano).
- Prompts integrados em `assets/prompts/`, com modelos em chinês e inglês escolhidos pelo idioma da interface e `{{TARGET_LANGUAGE}}` injetado na requisição.

Downloads do PP-OCRv6 LiteRT (<https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT>):

```bash
cd assets/models
litert=https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main
curl -fL -o detection/ppocrv6_small_det_640_fp32.tflite $litert/ppocrv6_small_det_640_fp32.tflite
for w in 320 640 960; do curl -fL -o ocr/ppocrv6_small_rec_${w}_fp32.tflite $litert/ppocrv6_small_rec_${w}_fp32.tflite; done
curl -fL -o ocr/characters.json $litert/characters.json
```

OCR coreano opcional (<https://huggingface.co/PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx>): baixe `inference.onnx` como `korean_PP-OCRv5_mobile_rec.onnx`; grave `PostProcess.character_dict` de `inference.yml` linha a linha em `korean_PP-OCRv5_mobile_rec_dict.txt` (11945 linhas).

## Projeto original e licença

- **Projeto original**: Manga Translator (Android), por **jedzqer**, <https://github.com/jedzqer/manga-translator-android>.
- **Relação**: Este projeto é um fork modificado do projeto original. O `LICENSE` na raiz mantém o aviso de direitos autorais original de `manga-translator-android` (`Copyright (C) 2026 jedzqer`) e o texto completo da AGPL-3.0.
- **Principais mudanças**: remoção da tradução on-line por IA, OCR on-line, tradução VL e seus menus de configuração; integração do mecanismo local VoxNexus; reformulação do nome/ícone do aplicativo, da interface no estilo Material 3, da leitura, das configurações e da tradução flutuante/bolha flutuante.
- **Obrigações da licença**: O código-fonte e as modificações deste fork são distribuídos sob **AGPL-3.0**. Ao redistribuir uma versão modificada ou oferecer o aplicativo como serviço de rede, é necessário disponibilizar o código-fonte correspondente completo sob AGPL-3.0 e preservar o aviso de direitos autorais e a licença originais. O modelo de detecção de dois rótulos incluído segue os termos AGPL-3.0 do Ultralytics YOLO26s-seg.
- **Onde ficam os avisos**: A página **Sobre e créditos** exibe o nome do aplicativo, o autor (略懂的大龙猫), o endereço do repositório, o motor de tradução off-line com a atribuição exigida “Powered by VoxNexus” e uma lista centralizada com nomes e licenças dos módulos de código aberto de terceiros; não exibe nomes/links do projeto original, notas de modificação nem textos completos de licenças. A linha de licença na interface mostra MITNC-1.0 conforme exigido pelo produto; a atribuição upstream AGPL-3.0 e os documentos completos de licenças de terceiros permanecem em `LICENSE`, `README*.md`, `THIRD_PARTY_NOTICES.md`, `ACKNOWLEDGMENTS.md` e `THIRD_PARTY_LICENSES/`. Inclua esses documentos ao distribuir um APK.

## Componentes de terceiros e créditos

Consulte [ACKNOWLEDGMENTS.md](./ACKNOWLEDGMENTS.md) para o agradecimento completo com versões e links, e [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) para os avisos formais.

- **Projeto original**: Manga Translator (Android), por **jedzqer**, <https://github.com/jedzqer/manga-translator-android>, AGPL-3.0.
- **Motor de tradução e modelos**: VoxNexus-MT-0.6B (VoxNexus MT Community License 1.0 + Gemma Terms of Use); mecanismo nativo VoxNexus / llama.cpp / ggml (MIT); LLVM libc++ (Apache-2.0 with LLVM Exceptions).
- **Detecção e OCR**: Ultralytics YOLO26s-seg (modelo de detecção AGPL-3.0); PaddleOCR / PP-OCRv6 LiteRT (Apache-2.0); OCR coreano opcional (Apache-2.0, não incluído).
- **Runtime Android e interface**: AndroidX / Jetpack (Apache-2.0), Material Components for Android (Apache-2.0), Kotlin / kotlinx.coroutines / kotlinx.serialization (Apache-2.0), OkHttp / Okio (Apache-2.0), Guava (Apache-2.0), JSpecify (Apache-2.0).
- **Inferência, arquivos e imagens**: Google LiteRT (Apache-2.0; traz transitivamente Google Play AI/Asset Delivery e Play Services, sujeitos aos Termos do Play Core SDK e à Android SDK License), Microsoft ONNX Runtime (MIT), Zip4j (Apache-2.0), Junrar (UnRAR License, apenas extração), Apache Commons Compress / Codec (Apache-2.0), XZ for Java (Public Domain), SLF4J (MIT), PDFBox-Android (Apache-2.0), Bouncy Castle (Bouncy Castle Licence), OpenCV 4.12.0 e OpenCV FSR (Apache-2.0), avif-coder 2.2.1 com bibliotecas nativas incluídas (metadados de licença inconsistentes; correção de alto risco pendente, ver `COMPLIANCE_AUDIT.md`).
- **Ferramentas de teste (não entram no APK de release)**: JUnit 4 (EPL-1.0), Robolectric (MIT), OkHttp MockWebServer (Apache-2.0), AndroidX Test (Apache-2.0), OW2 ASM (BSD-3-Clause), ICU4J (Unicode-3.0), javax.annotation (CDDL + GPLv2 with Classpath Exception), etc.

Consulte [THIRD_PARTY_NOTICES.md](./THIRD_PARTY_NOTICES.md) e [COMPLIANCE_AUDIT.md](./COMPLIANCE_AUDIT.md) para avisos formais e a auditoria completa de conformidade open source.
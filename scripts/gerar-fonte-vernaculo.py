"""Gera o subset da Noto Serif usado no texto vernáculo do template html-cards
e atualiza o @font-face embutido (base64) no template.html.

O dicionário exportado é um HTML único que funciona offline, por isso a fonte vai
dentro do template, e não como arquivo separado.

Requisitos: Python 3 com fonttools e brotli (pip install fonttools brotli).

Uso:
    python scripts/gerar-fonte-vernaculo.py caminho/para/NotoSerif[wdth,wght].ttf

Fonte de origem (OFL 1.1, sem nome reservado):
    https://github.com/google/fonts/tree/main/ofl/notoserif
"""
import base64
import io
import re
import sys
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

RAIZ = Path(__file__).resolve().parent.parent
SAIDA_WOFF2 = RAIZ / 'vendor' / 'fonts' / 'noto-serif' / 'NotoSerif-Vernaculo.woff2'
TEMPLATE = RAIZ / 'config' / 'templates' / 'html-cards' / 'template.html'

# Latim completo, IPA e diacríticos combinantes: o que as línguas indígenas e as
# transcrições fonéticas usam. Latin Extended-D fica inteiro: tem o saltillo (ꞌ),
# comum em ortografias indígenas.
FAIXAS = [
    (0x0020, 0x007E),  # ASCII
    (0x00A0, 0x00FF),  # Latin-1
    (0x0100, 0x024F),  # Latin Extended-A e B
    (0x0250, 0x02AF),  # IPA
    (0x02B0, 0x02FF),  # letras modificadoras (ʷ ʲ ˀ ˈ ː)
    (0x0300, 0x036F),  # diacríticos combinantes
    (0x03B2, 0x03B2),  # β (grego, só as letras que o IPA usa)
    (0x03B8, 0x03B8),  # θ
    (0x03C7, 0x03C7),  # χ
    (0x1AB0, 0x1AFF),  # diacríticos combinantes estendidos
    (0x1D00, 0x1DBF),  # extensões fonéticas
    (0x1DC0, 0x1DFF),  # diacríticos combinantes suplementares
    (0x1E00, 0x1EFF),  # Latin Extended Additional (ẽ, ỹ...)
    (0x2000, 0x206F),  # pontuação geral
    (0x20AC, 0x20AC),  # €
    (0x25CC, 0x25CC),  # círculo pontilhado (base de diacrítico isolado)
    (0x2C60, 0x2C7F),  # Latin Extended-C
    (0xA720, 0xA7FF),  # Latin Extended-D
    (0xAB30, 0xAB6F),  # Latin Extended-E
]

INICIO = '/* FONTE-VERNACULO:INICIO (gerado por scripts/gerar-fonte-vernaculo.py; não editar à mão) */'
FIM = '/* FONTE-VERNACULO:FIM */'


def gerar_woff2(origem: Path) -> bytes:
    fonte = TTFont(origem)
    # Largura normal fixa; peso variável só entre 400 e 700 (os pesos que o template usa)
    fonte = instancer.instantiateVariableFont(fonte, {'wdth': 100, 'wght': (400, 700)})
    # Recarrega a instância antes do subset: o objeto que sai do instancer mantém
    # tabelas carregadas sob demanda (gvar) que o subsetter não consegue recortar
    intermediario = io.BytesIO()
    fonte.save(intermediario)
    intermediario.seek(0)
    fonte = TTFont(intermediario)

    opcoes = subset.Options()
    opcoes.flavor = 'woff2'
    opcoes.hinting = False
    opcoes.layout_features = ['ccmp', 'locl', 'mark', 'mkmk', 'kern', 'liga', 'calt']
    opcoes.name_IDs = ['*']
    opcoes.notdef_outline = True
    unicodes = [cp for ini, fim in FAIXAS for cp in range(ini, fim + 1)]
    sub = subset.Subsetter(options=opcoes)
    sub.populate(unicodes=unicodes)
    sub.subset(fonte)

    buffer = io.BytesIO()
    fonte.flavor = 'woff2'
    fonte.save(buffer)
    return buffer.getvalue()


def atualizar_template(woff2: bytes) -> None:
    b64 = base64.b64encode(woff2).decode('ascii')
    bloco = (
        f'{INICIO}\n'
        '        /* Noto Serif (c) The Noto Project Authors, SIL Open Font License 1.1.\n'
        '           Subset: latim, IPA e diacríticos combinantes. Licença: vendor/fonts/noto-serif/OFL.txt */\n'
        '        @font-face {\n'
        '            font-family: "Noto Serif Vernaculo";\n'
        f'            src: url(data:font/woff2;base64,{b64}) format("woff2");\n'
        '            font-weight: 400 700;\n'
        '            font-style: normal;\n'
        '            font-display: swap;\n'
        '        }\n'
        f'        {FIM}'
    )
    texto = TEMPLATE.read_text(encoding='utf-8')
    padrao = re.compile(re.escape(INICIO) + r'.*?' + re.escape(FIM), re.S)
    if not padrao.search(texto):
        sys.exit(f'Marcadores FONTE-VERNACULO não encontrados em {TEMPLATE}')
    texto = padrao.sub(lambda _: bloco, texto, count=1)
    TEMPLATE.write_text(texto, encoding='utf-8', newline='')


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    woff2 = gerar_woff2(Path(sys.argv[1]))
    SAIDA_WOFF2.parent.mkdir(parents=True, exist_ok=True)
    SAIDA_WOFF2.write_bytes(woff2)
    atualizar_template(woff2)
    print(f'{SAIDA_WOFF2.relative_to(RAIZ)}: {len(woff2) / 1024:.0f} KB')
    print(f'{TEMPLATE.relative_to(RAIZ)}: @font-face atualizado ({len(woff2) * 4 / 3 / 1024:.0f} KB em base64)')


if __name__ == '__main__':
    main()

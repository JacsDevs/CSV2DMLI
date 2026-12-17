const ESCAPES_LATEX = {
    '\\': '\\textbackslash{}',
    '{': '\\{', '}': '\\}',
    '$': '\\$', '&': '\\&',
    '%': '\\%', '#': '\\#',
    '_': '\\_', '^': '\\textasciicircum{}',
    '~': '\\textasciitilde{}',
    '<': '\\textless{}', '>': '\\textgreater{}'
};

// "\|" do Markdown (barra vertical dentro de uma célula) fica protegido por este marcador
// enquanto as linhas da tabela são divididas nas barras
const PIPE_ESCAPADO = '\u0001';
// Marca o lugar de cada tabela no texto enquanto o resto é convertido
const MARCA_TABELA = '\u0002';

/** Escapa os caracteres especiais do LaTeX e converte negrito e itálico. */
function converterInline(texto) {
    let latex = texto.replace(/[\\{}$&%#_^~<>]/g, (c) => ESCAPES_LATEX[c] || c);

    // Negrito
    latex = latex.replace(/\*\*(.*?)\*\*/g, '\\textbf{$1}');
    latex = latex.replace(/__(.*?)__/g, '\\textbf{$1}');

    // Itálico
    latex = latex.replace(/\*(.*?)\*/g, '\\textit{$1}');
    latex = latex.replace(/_(.*?)_/g, '\\textit{$1}');

    return latex.split(PIPE_ESCAPADO).join('\\textbar{}');
}

const RE_SEPARADOR_TABELA = /^\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?$/;

function dividirCelulas(linha) {
    let l = linha.trim();
    if (l.startsWith('|')) l = l.slice(1);
    if (l.endsWith('|')) l = l.slice(0, -1);
    return l.split('|').map(c => c.trim());
}

/**
 * Tabela GFM → tabular (booktabs). Tabelas curtas usam colunas l/c/r; com texto longo ou
 * quebra de linha (<br>, que o editor grava dentro das células) as colunas viram p{} de
 * mesma largura, para a tabela caber na largura do texto. Centralizada e sem flutuar (sem
 * \begin{table}): fica no ponto do texto onde foi escrita.
 */
function converterTabela(linhas) {
    const cabecalho = dividirCelulas(linhas[0]);
    const alinhamentos = dividirCelulas(linhas[1]).map(s => {
        const esq = s.startsWith(':'), dir = s.endsWith(':');
        return esq && dir ? 'c' : dir ? 'r' : 'l';
    });
    const numCols = cabecalho.length;
    const corpo = linhas.slice(2).map(dividirCelulas);

    // Completa ou corta cada linha no número de colunas do cabeçalho, como no GFM
    const ajustar = cels => Array.from({ length: numCols }, (_, i) => cels[i] ?? '');
    const todas = [cabecalho, ...corpo].map(ajustar);

    const temQuebra = todas.some(l => l.some(c => /<br\s*\/?>/i.test(c)));
    const maiorLinha = Math.max(...todas.map(l => l.join('').length));
    const colunasLargas = temQuebra || maiorLinha > 70;

    const especificacao = alinhamentos.slice(0, numCols).concat(Array(numCols).fill('l')).slice(0, numCols).map(a => {
        if (!colunasLargas) return a;
        const ajuste = a === 'c' ? '\\centering' : a === 'r' ? '\\raggedleft' : '\\raggedright';
        return `>{${ajuste}\\arraybackslash}p{\\dimexpr\\linewidth/${numCols}-2\\tabcolsep\\relax}`;
    }).join('');

    const celula = c => c.split(/<br\s*\/?>/i).map(converterInline).join(colunasLargas ? '\\newline ' : ' ');
    const linha = (cels, negrito = false) => cels.map(c => {
        const conteudo = celula(c);
        return negrito && conteudo ? `\\textbf{${conteudo}}` : conteudo;
    }).join(' & ') + ' \\\\';

    return [
        '\\begin{center}',
        `\\begin{tabular}{${especificacao}}`,
        '\\toprule',
        linha(todas[0], true),
        '\\midrule',
        ...todas.slice(1).map(l => linha(l)),
        '\\bottomrule',
        '\\end{tabular}',
        '\\end{center}'
    ].join('\n');
}

/**
 * Retira as tabelas do texto, trocando cada uma por uma linha com um marcador. Uma tabela é
 * uma linha com "|" seguida da linha separadora (| --- | :---: |) e das linhas com "|" que
 * vêm logo depois.
 */
function extrairTabelas(texto) {
    const tabelas = [];
    const entrada = texto.split('\n');
    const saida = [];
    for (let i = 0; i < entrada.length; i++) {
        const atual = entrada[i];
        const proxima = entrada[i + 1];
        if (atual.includes('|') && proxima !== undefined && RE_SEPARADOR_TABELA.test(proxima.trim()) && proxima.includes('-')) {
            const bloco = [atual, proxima];
            i += 2;
            while (i < entrada.length && entrada[i].trim() && entrada[i].includes('|')) {
                bloco.push(entrada[i]);
                i++;
            }
            i--;
            saida.push(`${MARCA_TABELA}${tabelas.length}${MARCA_TABELA}`);
            tabelas.push(converterTabela(bloco));
        } else {
            saida.push(atual);
        }
    }
    return { texto: saida.join('\n'), tabelas };
}

export function converterMarkdownParaLatex(markdown) {
    if (!markdown) return '';

    const { texto, tabelas } = extrairTabelas(String(markdown).replace(/\\\|/g, PIPE_ESCAPADO));

    let latex = converterInline(texto);

    // Títulos (até h3)
    latex = latex.replace(/^### (.*$)/gim, '\\subsubsection*{$1}');
    latex = latex.replace(/^## (.*$)/gim, '\\subsection*{$1}');
    latex = latex.replace(/^# (.*$)/gim, '\\section*{$1}');

    // Listas simples: linhas que começam com "-" ou "*"
    let inList = false;
    const finalLines = [];
    for (let line of latex.split('\n')) {
        if (/^[\-\*]\s+(.*)/.test(line.trim())) {
            if (!inList) {
                finalLines.push('\\begin{itemize}');
                inList = true;
            }
            finalLines.push(line.replace(/^[\-\*]\s+(.*)/, '\\item $1'));
        } else {
            if (inList) {
                finalLines.push('\\end{itemize}');
                inList = false;
            }
            finalLines.push(line);
        }
    }
    if (inList) finalLines.push('\\end{itemize}');

    latex = finalLines.join('\n\n'); // Parágrafos do Markdown viram parágrafos do LaTeX (linha em branco)

    // Remove linhas em branco repetidas
    latex = latex.replace(/\n\n\n+/g, '\n\n');

    // Devolve as tabelas no lugar dos marcadores, depois da junção acima: uma linha em
    // branco dentro do tabular interromperia a compilação
    const reMarca = new RegExp(`${MARCA_TABELA}(\\d+)${MARCA_TABELA}`, 'g');
    return latex.replace(reMarca, (_, n) => tabelas[Number(n)]);
}

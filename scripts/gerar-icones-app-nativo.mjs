// Gera android-template-nativo/.../Icones.kt a partir dos ícones SVG do template HTML (<symbol id="ic-…">),
// para o app nativo usar os mesmos desenhos. Uso (na raiz do projeto): node scripts/gerar-icones-app-nativo.mjs
//
// Ícones de traço: no HTML a largura é var(--icone-traco, 1) em unidades do viewBox (24) e cada
// tamanho de ícone ajusta essa variável para o traço ficar com ~1px na tela. No app a largura é
// multiplicada por "traco" (ver Icone() em Icones.kt), que segue a mesma regra.
import fs from 'node:fs';
const tpl = fs.readFileSync('config/templates/html-cards/template.html', 'utf8');
const nomes = {
  busca: 'Busca', cards: 'Cards', lista: 'Lista', salvo: 'Salvo', 'salvo-marcado': 'SalvoMarcado', categorias: 'Categorias',
  ajustes: 'Ajustes', som: 'Som', pausa: 'Pausa', play: 'Play', fechar: 'Fechar', info: 'Info', chevron: 'Chevron',
  'seta-esquerda': 'Voltar', 'seta-direita': 'Avancar', 'seta-cima': 'SetaCima', acessibilidade: 'Acessibilidade', olho: 'Olho',
  filtro: 'Filtro', 'filtro-ativo': 'FiltroAtivo', 'coluna-1': 'Coluna1', 'coluna-2': 'Coluna2', 'sem-imagem': 'SemImagem',
};
const num = (v) => Number(v);
const attr = (tag, a) => { const m = tag.match(new RegExp('\\s' + a + '="([^"]*)"')); return m ? m[1] : null; };

function formas(conteudo) {
  const out = [];
  // Grupos (<g fill="none" stroke="currentColor" …>, aninhados ou não): fill e stroke herdados;
  // o ícone sem grupo é preenchido (fill: currentColor do .icone)
  const pilha = [{ fill: 'currentColor', stroke: 'none' }];
  for (const m of conteudo.matchAll(/<\/g>|<g\b[^>]*>|<(path|circle|rect)\b[^>]*\/?>/g)) {
    const t = m[0], tipo = m[1];
    if (t === '</g>') { pilha.pop(); continue; }
    const herdado = pilha[pilha.length - 1];
    if (t.startsWith('<g')) {
      pilha.push({ fill: attr(t, 'fill') ?? herdado.fill, stroke: attr(t, 'stroke') ?? herdado.stroke });
      continue;
    }
    let d;
    if (tipo === 'path') d = attr(t, 'd');
    else if (tipo === 'circle') {
      const cx = num(attr(t, 'cx')), cy = num(attr(t, 'cy')), r = num(attr(t, 'r'));
      d = `M${cx - r},${cy}a${r},${r} 0 1,0 ${2 * r},0a${r},${r} 0 1,0 ${-2 * r},0z`;
    } else {
      const x = num(attr(t, 'x')), y = num(attr(t, 'y')), w = num(attr(t, 'width')), h = num(attr(t, 'height')), rx = num(attr(t, 'rx') || 0);
      d = `M${x + rx},${y}h${w - 2 * rx}a${rx},${rx} 0 0 1 ${rx},${rx}v${h - 2 * rx}a${rx},${rx} 0 0 1 ${-rx},${rx}h${-(w - 2 * rx)}a${rx},${rx} 0 0 1 ${-rx},${-rx}v${-(h - 2 * rx)}a${rx},${rx} 0 0 1 ${rx},${-rx}z`;
    }
    const fill = attr(t, 'fill') ?? herdado.fill;
    const stroke = attr(t, 'stroke') ?? herdado.stroke;
    const contorno = stroke !== 'none' ? (attr(t, 'stroke-width') ? num(attr(t, 'stroke-width')) : 1) : 0;
    const preenche = fill !== 'none';
    out.push({ d, alfa: attr(t, 'opacity') ? num(attr(t, 'opacity')) : 1, contorno, preenche });
  }
  return out;
}

const defs = [];
for (const [id, nome] of Object.entries(nomes)) {
  const m = tpl.match(new RegExp('<symbol id="ic-' + id + '" viewBox="([^"]*)"[^>]*>([^]*?)</symbol>'));
  if (!m) throw new Error('ícone não encontrado: ' + id);
  defs.push({ nome, viewBox: m[1].trim().split(/\s+/).map(Number), formas: formas(m[2]) });
}

const kt = (s) => JSON.stringify(s);
let saida = `package br.com.csv2dmli.nativo

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// GERADO a partir dos ícones SVG de config/templates/html-cards/template.html (os mesmos
// desenhos do app HTML). Para atualizar: node scripts/gerar-icones-app-nativo.mjs

internal class Forma(val d: String, val alfa: Float = 1f, val contorno: Float = 0f, val preenche: Boolean = true)

/** Desenho de um ícone; o vetor de cada largura de traço fica guardado. */
class DesenhoIcone private constructor(
    private val nome: String, private val x: Float, private val y: Float, private val w: Float, private val h: Float,
    private val formas: Array<out Forma>,
) {
    private val vetores = HashMap<Int, ImageVector>()

    /** [traco]: multiplica a largura do contorno (--icone-traco do HTML). */
    fun vetor(traco: Float): ImageVector = vetores.getOrPut((traco * 100).toInt()) {
        ImageVector.Builder(nome, 24.dp, 24.dp, w, h).apply {
            group(translationX = -x, translationY = -y) {
                formas.forEach { f ->
                    addPath(
                        addPathNodes(f.d),
                        fill = if (f.preenche) SolidColor(Color.Black) else null,
                        fillAlpha = f.alfa,
                        stroke = if (f.contorno > 0f) SolidColor(Color.Black) else null,
                        strokeLineWidth = f.contorno * traco,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
            }
        }.build()
    }

    internal companion object {
        fun criar(nome: String, x: Float, y: Float, w: Float, h: Float, vararg formas: Forma) = DesenhoIcone(nome, x, y, w, h, formas)
    }
}

/**
 * Ícone na cor e no tamanho dados. O traço segue o HTML: 22 px = 1 e ícones menores engrossam a
 * linha (18 px = 1,2; 15 px = 1,45) para ela continuar com ~1 px na tela.
 */
@Composable
fun Icone(desenho: DesenhoIcone, cor: Color, tamanho: Dp, modifier: Modifier = Modifier, traco: Float = maxOf(1f, 22f / tamanho.value)) {
    val vetor = remember(desenho, traco) { desenho.vetor(traco) }
    Icon(vetor, null, modifier.size(tamanho), tint = cor)
}

object Icones {
`;
for (const d of defs) {
  const [x, y, w, h] = d.viewBox;
  const formasKt = d.formas.map(f => `Forma(${kt(f.d)}${f.alfa !== 1 ? `, alfa = ${f.alfa}f` : ''}${f.contorno ? `, contorno = ${f.contorno}f` : ''}${f.preenche ? '' : ', preenche = false'})`).join(',\n            ');
  saida += `    val ${d.nome}: DesenhoIcone by lazy {\n        DesenhoIcone.criar(\n            ${kt(d.nome)}, ${x}f, ${y}f, ${w}f, ${h}f,\n            ${formasKt},\n        )\n    }\n`;
}
saida += '}\n';
fs.writeFileSync('android-template-nativo/app/src/main/java/br/com/csv2dmli/nativo/Icones.kt', saida);
console.log(defs.map(d => `${d.nome}(${d.formas.map(f => (f.preenche ? 'p' : '') + (f.contorno ? 'c' : '')).join('/')})`).join(' '));

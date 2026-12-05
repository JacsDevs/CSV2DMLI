package br.com.csv2dmli.nativo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * Um único áudio por vez (pronúncias, exemplos e frases). Tocar o mesmo áudio de novo para;
 * tocar outro troca. O vídeo usa um player próprio e pausa este ao abrir.
 */
class ReprodutorAudio(context: Context) {
    private val player = ExoPlayer.Builder(context).build()
    /** Caminho do áudio tocando agora, para o botão mostrar "parar". */
    val tocando = mutableStateOf<String?>(null)
    /** Chamado quando um áudio não pode ser reproduzido (para avisar o usuário). */
    var aoFalhar: (() -> Unit)? = null
    /** Próximo passo de uma leitura em sequência (texto inteiro); null para um áudio solto. */
    private var aoTerminar: (() -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) {
                if (estado == Player.STATE_ENDED) {
                    tocando.value = null
                    val seguinte = aoTerminar
                    aoTerminar = null
                    seguinte?.invoke()
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                tocando.value = null
                val seguinte = aoTerminar
                aoTerminar = null
                // Na leitura do texto, uma frase que falha passa para a seguinte (como o HTML)
                if (seguinte != null) seguinte() else aoFalhar?.invoke()
            }
        })
    }

    fun alternar(caminho: String, uri: Uri) {
        if (tocando.value == caminho && player.isPlaying) {
            parar()
            return
        }
        tocar(caminho, uri)
    }

    /** Toca do início; [depois] é chamado ao terminar (ou se falhar). */
    fun tocar(caminho: String, uri: Uri, depois: (() -> Unit)? = null) {
        aoTerminar = null
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        tocando.value = caminho
        aoTerminar = depois
    }

    fun parar() {
        aoTerminar = null
        player.stop()
        tocando.value = null
    }

    fun liberar() = player.release()
}

/**
 * Ações de mídia compartilhadas pelas telas: um áudio ou um vídeo por vez, a leitura de um
 * texto inteiro (tocaTexto do HTML) e a frase destacada (destacarFrase).
 */
class AcoesMidia(
    val midias: MidiasOffline,
    val audio: ReprodutorAudio,
) {
    /** Vídeo de pronúncia no player flutuante (PlayerFlutuante.kt) e a posição do botão que o abriu. */
    val video = mutableStateOf<VideoAberto?>(null)
    val ancora = mutableStateOf<Rect?>(null)
    /** Última posição de cada botão de vídeo na tela (Modifier.donoDoVideo). */
    val posicoes = HashMap<Any, Rect>()
    /** Vídeo das acepções tocando no próprio quadro (um por vez). */
    val videoEmbutido = mutableStateOf<Any?>(null)
    /** Texto em leitura (o botão vira "parar") e frase destacada, por chave. */
    val leitura = mutableStateOf<Any?>(null)
    val fraseAtiva = mutableStateOf<Any?>(null)

    fun tocarAudio(caminho: String) {
        val uri = midias.uri(caminho) ?: return
        fecharVideo()
        videoEmbutido.value = null
        pararLeitura()
        audio.alternar(caminho, uri)
    }

    /** Abre o vídeo junto ao botão [dono]; tocar no mesmo botão de novo fecha. */
    fun alternarVideo(caminho: String, dono: Any) {
        if (video.value?.dono === dono) {
            fecharVideo()
            return
        }
        val uri = midias.uri(caminho) ?: return
        pararLeitura()
        audio.parar()
        videoEmbutido.value = null
        ancora.value = posicoes[dono]
        video.value = VideoAberto(caminho, uri, dono)
    }

    fun fecharVideo() {
        video.value = null
        ancora.value = null
    }

    /**
     * Lê as frases com áudio do texto [dono] em sequência, destacando cada uma ([frases]: chave da
     * frase → caminho do áudio). Tocar de novo durante a leitura para.
     */
    fun lerTexto(dono: Any, frases: List<Pair<Any, String>>) {
        if (leitura.value == dono) {
            pararLeitura()
            fraseAtiva.value = null
            return
        }
        if (frases.isEmpty()) return
        pararLeitura()
        fecharVideo()
        videoEmbutido.value = null
        audio.parar()
        leitura.value = dono
        fun tocar(i: Int) {
            if (leitura.value != dono) return
            if (i >= frases.size) {
                leitura.value = null
                fraseAtiva.value = null
                return
            }
            val (chave, caminho) = frases[i]
            fraseAtiva.value = chave
            val uri = midias.uri(caminho)
            if (uri == null) {
                // Pacote de mídia não baixado: o pedido de download já abriu
                leitura.value = null
                return
            }
            audio.tocar(caminho, uri) { tocar(i + 1) }
        }
        tocar(0)
    }

    /** Toque numa frase: destaca (mesmo sem áudio) e toca só ela (playAudio_frase). */
    fun tocarFrase(chave: Any, caminho: String) {
        pararLeitura()
        audio.parar()
        fraseAtiva.value = chave
        if (caminho.isBlank() || !midias.existe(caminho)) return
        val uri = midias.uri(caminho) ?: return
        fecharVideo()
        videoEmbutido.value = null
        audio.tocar(caminho, uri)
    }

    fun pararLeitura() {
        if (leitura.value != null) {
            leitura.value = null
            audio.parar()
        }
    }

    /** Ao sair de um verbete ou trocar de tela: nada continua tocando. */
    fun pararTudo() {
        pararLeitura()
        audio.parar()
        fecharVideo()
        videoEmbutido.value = null
    }
}

/** Imagens dos assets ou de pacotes baixados, reduzidas para a tela e guardadas em cache. */
object CarregadorImagens {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun carregar(context: Context, uri: Uri, ladoMaximo: Int): Bitmap? = withContext(Dispatchers.IO) {
        val chave = "$uri@$ladoMaximo"
        cache.get(chave)?.let { return@withContext it }
        runCatching {
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            abrir(context, uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
            var amostra = 1
            while (maxOf(limites.outWidth, limites.outHeight) / (amostra * 2) >= ladoMaximo) amostra *= 2
            val opcoes = BitmapFactory.Options().apply { inSampleSize = amostra }
            abrir(context, uri)?.use { BitmapFactory.decodeStream(it, null, opcoes) }
        }.getOrNull()?.also { cache.put(chave, it) }
    }

    private fun abrir(context: Context, uri: Uri): InputStream? = when (uri.scheme) {
        "asset" -> context.assets.open(uri.path!!.removePrefix("/"))
        "file" -> File(uri.path!!).inputStream()
        else -> null   // imagens remotas não são carregadas (o app funciona offline)
    }
}

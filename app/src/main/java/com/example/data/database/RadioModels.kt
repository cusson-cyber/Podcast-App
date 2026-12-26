package com.example.data.database

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class RadioProgram(
    val title: String,
    val time: String,
    val host: String,
    val description: String = ""
)

@Immutable
@Serializable
data class RadioStation(
    val id: String,
    val name: String,
    val region: String,
    val streamUrl: String,
    val imageUrl: String,
    val description: String = "",
    val category: String = "Rádio",
    val programs: List<RadioProgram> = emptyList(),
    val websiteUrl: String = "",
    val isCustom: Boolean = false
)

val GlobalRadios = listOf(
    // --- ANGOLA ---
    RadioStation(
        id = "rna_canal_a",
        name = "RNA - Canal A",
        region = "Angola",
        streamUrl = "https://stream.zeno.fm/f3wvbb754wzuv",
        imageUrl = "https://picsum.photos/id/101/400/400",
        description = "Rádio Nacional de Angola - O canal de todos os angolanos. Notícias e programas de interesse público.",
        category = "Notícias",
        websiteUrl = "https://mytuner-radio.com/pt/radio/rna-canal-a-418998/",
        programs = listOf(
            RadioProgram("Manhã Informativa", "07:00 - 09:00", "Equipa RNA"),
            RadioProgram("Jornal das 13", "13:00 - 14:00", "Redação Central")
        )
    ),
    RadioStation(
        id = "radio_mais",
        name = "Rádio Mais",
        region = "Angola",
        streamUrl = "https://radios2.justweb.pt/8024/stream",
        imageUrl = "https://picsum.photos/id/102/400/400",
        description = "A primeira rádio privada de Angola. Proximidade e inovação tecnológica ao serviço do ouvinte.",
        category = "Geral",
        websiteUrl = "http://radiomais.ao/emissao-online/",
        programs = listOf(
            RadioProgram("Kialumingo", "09:00 - 12:00", "Salú Gonçalves")
        )
    ),
    RadioStation(
        id = "lac_luanda",
        name = "LAC - Luanda Antena Comercial",
        region = "Angola",
        streamUrl = "https://centova5.unstoppablestream.com/proxy/lacluanda/stream",
        imageUrl = "https://picsum.photos/id/103/400/400",
        description = "LAC - A rádio que mexe com a cidade. Referência em entretenimento e informação urbana em Luanda.",
        category = "Música & Info",
        websiteUrl = "https://mytuner-radio.com/pt/radio/lac-luanda-antena-comercial-397525/"
    ),
    RadioStation(
        id = "radio_ecclesia",
        name = "Rádio Ecclesia",
        region = "Angola",
        streamUrl = "https://stream.zeno.fm/ecclesia975",
        imageUrl = "https://picsum.photos/id/104/400/400",
        description = "Emissora Católica de Angola. Programação focada em valores espirituais e sociais.",
        category = "Religião",
        websiteUrl = "https://mytuner-radio.com/pt/radio/radio-ecclesia-399169/"
    ),
    RadioStation(
        id = "radio_essencial",
        name = "Rádio Essencial",
        region = "Angola",
        streamUrl = "https://stream.zeno.fm/8q0vbb754wzuv",
        imageUrl = "https://picsum.photos/id/107/400/400",
        description = "Rádio Essencial - Angola. Informação e entretenimento com qualidade.",
        category = "Geral",
        websiteUrl = "https://mytuner-radio.com/pt/radio/radio-essencial2-502889/"
    ),
    RadioStation(
        id = "radio_mfm_angola",
        name = "Rádio MFM Angola",
        region = "Angola",
        streamUrl = "https://stream.zeno.fm/y1wvbb754wzuv",
        imageUrl = "https://picsum.photos/id/108/400/400",
        description = "MFM Angola - 91.7 MHz. A rádio que toca a sua música.",
        category = "Música",
        websiteUrl = "https://mytuner-radio.com/pt/radio/radio-mfm-angola-431536/"
    ),
    // --- PORTUGAL ---
    RadioStation(
        id = "antena_1_pt",
        name = "Antena 1 (RTP)",
        region = "Portugal",
        streamUrl = "https://streaming-live.rtp.pt/liveradio/antena180a/playlist.m3u8?DVR",
        imageUrl = "https://picsum.photos/id/11/400/400",
        description = "A rádio pública portuguesa. Informação rigorosa, cultura, música nacional e desporto em direto.",
        category = "Notícias",
        websiteUrl = "https://www.rtp.pt/play/direto/antena1",
        programs = listOf(
            RadioProgram("Portugal em Direto", "18:00 - 19:00", "Equipa RTP")
        )
    ),
    RadioStation(
        id = "antena_2_pt",
        name = "Antena 2 (RTP)",
        region = "Portugal",
        streamUrl = "https://streaming-live.rtp.pt/liveradio/antena280a/playlist.m3u8?DVR",
        imageUrl = "https://picsum.photos/id/13/400/400",
        description = "Rádio dedicada à música clássica e à cultura erudita. Produções de alta qualidade sonora.",
        category = "Clássica",
        websiteUrl = "https://www.rtp.pt/play/direto/antena2"
    ),
    RadioStation(
        id = "antena_3_pt",
        name = "Antena 3 (RTP)",
        region = "Portugal",
        streamUrl = "https://streaming-live.rtp.pt/liveradio/antena380a/playlist.m3u8?DVR",
        imageUrl = "https://picsum.photos/id/14/400/400",
        description = "A voz da nova música portuguesa. Alternativa, urbana e sempre ligada às tendências.",
        category = "Música Alternativa",
        websiteUrl = "https://www.rtp.pt/play/direto/antena3"
    ),
    RadioStation(
        id = "sic_noticias_audio",
        name = "SIC Notícias (Áudio)",
        region = "Portugal",
        streamUrl = "https://d277k9d1h9dro4.cloudfront.net/out/v1/293e7c3464824cbd8818ab8e49dc5fe9/index.m3u8",
        imageUrl = "https://picsum.photos/id/15/400/400",
        description = "Acompanhe a emissão da SIC Notícias em tempo real. Informação contínua e análise profunda.",
        category = "Notícias",
        websiteUrl = "https://sicnoticias.pt/"
    ),
    RadioStation(
        id = "radio_comercial",
        name = "Rádio Comercial",
        region = "Portugal",
        streamUrl = "https://stream.bauermedia.pt/comercial.mp3",
        imageUrl = "https://picsum.photos/id/105/400/400",
        description = "O melhor mix de música e a equipa das manhãs mais ouvida de Portugal. Líder de audiências.",
        category = "Música",
        websiteUrl = "https://radiocomercial.pt/",
        programs = listOf(
            RadioProgram("Manhãs da Comercial", "07:00 - 11:00", "Pedro Ribeiro, Vasco Palmeirim")
        )
    ),
    RadioStation(
        id = "rfm_pt",
        name = "RFM",
        region = "Portugal",
        streamUrl = "https://radio.rfm.pt/rfm.mp3",
        imageUrl = "https://picsum.photos/id/12/400/400",
        description = "Só grandes músicas! RFM - A rádio que não sai da sua cabeça. Entretenimento e sucessos mundiais.",
        category = "Música",
        websiteUrl = "https://rfm.sapo.pt/"
    ),
    RadioStation(
        id = "m80_radio",
        name = "M80 Rádio",
        region = "Portugal",
        streamUrl = "https://stream.bauermedia.pt/m80.mp3",
        imageUrl = "https://picsum.photos/id/106/400/400",
        description = "Se a sua vida tem uma música, ela toca na M80. Os grandes sucessos dos anos 70, 80 e 90.",
        category = "Música 80s",
        websiteUrl = "https://m80.pt/"
    ),
    RadioStation(
        id = "renascenca_pt",
        name = "Rádio Renascença",
        region = "Portugal",
        streamUrl = "https://s3.voscast.com:10217/stream",
        imageUrl = "https://picsum.photos/id/10/400/400",
        description = "Renascença - A música da sua vida. Informação de confiança e entretenimento familiar.",
        category = "Geral",
        websiteUrl = "https://rr.sapo.pt/"
    ),
    // --- PALOP ---
    RadioStation(
        id = "rm_mocambique",
        name = "Rádio Moçambique (Emissão Nacional)",
        region = "PALOP",
        streamUrl = "https://stream.zeno.fm/5f7qv5w5u9duv",
        imageUrl = "https://picsum.photos/id/111/400/400",
        description = "A emissora pública de Moçambique. Informação, cultura e música moçambicana.",
        category = "Notícias",
        websiteUrl = "https://www.rm.co.mz/"
    ),
    RadioStation(
        id = "rcv_caboverde",
        name = "RCV - Rádio de Cabo Verde",
        region = "PALOP",
        streamUrl = "https://stream.zeno.fm/462s7mzhv6duv",
        imageUrl = "https://picsum.photos/id/112/400/400",
        description = "A rádio pública de Cabo Verde. Ligada às ilhas e à diáspora.",
        category = "Notícias",
        websiteUrl = "https://www.rtc.cv/"
    ),
    // --- BRASIL ---
    RadioStation(
        id = "cbn_sp",
        name = "CBN São Paulo",
        region = "Brasil",
        streamUrl = "https://midia.cbn.globo.com/cbn/saopaulo/saopaulo.m3u8",
        imageUrl = "https://picsum.photos/id/201/400/400",
        description = "A rádio que toca notícia. Informação em tempo real sobre o Brasil e o mundo.",
        category = "Notícias",
        websiteUrl = "https://cbn.globo.com/sao-paulo/"
    ),
    RadioStation(
        id = "jovem_pan_fm",
        name = "Jovem Pan FM",
        region = "Brasil",
        streamUrl = "https://icecast-jovempan.akamaized.net/jpfm_mp3",
        imageUrl = "https://picsum.photos/id/202/400/400",
        description = "A rádio número 1 do Brasil. Hits, entretenimento e informação.",
        category = "Música & Info",
        websiteUrl = "https://jovempan.com.br/"
    ),
    RadioStation(
        id = "band_news_fm_sp",
        name = "BandNews FM SP",
        region = "Brasil",
        streamUrl = "https://bandnewsfm.band.com.br/stream/fm_sao_paulo.m3u8",
        imageUrl = "https://picsum.photos/id/203/400/400",
        description = "Em 20 minutos, tudo pode mudar. A rádio de notícia da Band.",
        category = "Notícias",
        websiteUrl = "https://www.band.uol.com.br/bandnews-fm"
    ),
    RadioStation(
        id = "nova_brasil_fm",
        name = "NovaBrasil FM",
        region = "Brasil",
        streamUrl = "https://streaming.novabrasilfm.com.br/novabrasil.mp3",
        imageUrl = "https://picsum.photos/id/204/400/400",
        description = "A rádio da moderna MPB. O melhor da música brasileira.",
        category = "Música (MPB)",
        websiteUrl = "https://novabrasilfm.com.br/"
    )
)

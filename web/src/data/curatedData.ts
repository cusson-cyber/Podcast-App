import type { PodcastChannel, PodcastEpisode, RadioStation } from '../types/models';

export const LYDRA_CATEGORIES = [
  'Todos',
  'Notícias',
  'Tecnologia e Inovação',
  'Geopolítica',
  'Humanidades e Ciências Sociais',
  'Cultura, Arte e Entretenimento',
  'Saúde e Bem-estar',
  'Negócios e Economia',
  'Ciências Fundamentais',
  'Ambiente e Sustentabilidade',
  'Música',
  'Educação e Formação'
] as const;

export const LYDRA_COUNTRIES = ['Todos', 'Angola', 'Portugal', 'PALOP', 'Brasil', 'Internacional'] as const;

export const CURATED_RADIOS: RadioStation[] = [
  // --- ANGOLA ---
  {
    id: 'rna_canal_a',
    name: 'RNA - Canal A',
    region: 'Angola',
    streamUrl: 'https://stream.zeno.fm/f3wvbb754wzuv',
    imageUrl: 'https://picsum.photos/id/101/400/400',
    description: 'Rádio Nacional de Angola — Notícias e programas de interesse público.',
    category: 'Notícias',
    websiteUrl: 'https://mytuner-radio.com/pt/radio/rna-canal-a-418998/',
    programs: [
      { title: 'Manhã Informativa', time: '07:00 - 09:00', host: 'Equipa RNA' },
      { title: 'Jornal das 13', time: '13:00 - 14:00', host: 'Redação Central' }
    ]
  },
  {
    id: 'radio_mais',
    name: 'Rádio Mais',
    region: 'Angola',
    streamUrl: 'https://radios2.justweb.pt/8024/stream',
    imageUrl: 'https://picsum.photos/id/102/400/400',
    description: 'A primeira rádio privada de Angola. Proximidade e informação.',
    category: 'Geral',
    websiteUrl: 'http://radiomais.ao/emissao-online/',
    programs: [{ title: 'Kialumingo', time: '09:00 - 12:00', host: 'Salú Gonçalves' }]
  },
  {
    id: 'lac_luanda',
    name: 'LAC - Luanda Antena Comercial',
    region: 'Angola',
    streamUrl: 'https://centova5.unstoppablestream.com/proxy/lacluanda/stream',
    imageUrl: 'https://picsum.photos/id/103/400/400',
    description: 'Referência em entretenimento e informação urbana em Luanda.',
    category: 'Música & Info'
  },
  {
    id: 'radio_ecclesia',
    name: 'Rádio Ecclesia',
    region: 'Angola',
    streamUrl: 'https://stream.zeno.fm/ecclesia975',
    imageUrl: 'https://picsum.photos/id/104/400/400',
    description: 'Emissora Católica de Angola. Valores espirituais e sociais.',
    category: 'Religião'
  },
  {
    id: 'radio_essencial',
    name: 'Rádio Essencial',
    region: 'Angola',
    streamUrl: 'https://stream.zeno.fm/8q0vbb754wzuv',
    imageUrl: 'https://picsum.photos/id/107/400/400',
    description: 'Informação e entretenimento de Angola.',
    category: 'Geral'
  },
  {
    id: 'radio_mfm_angola',
    name: 'Rádio MFM Angola',
    region: 'Angola',
    streamUrl: 'https://stream.zeno.fm/y1wvbb754wzuv',
    imageUrl: 'https://picsum.photos/id/108/400/400',
    description: 'MFM Angola — 91.7 MHz. A rádio que toca a sua música.',
    category: 'Música'
  },
  // --- PORTUGAL ---
  {
    id: 'antena_1_pt',
    name: 'Antena 1 (RTP)',
    region: 'Portugal',
    streamUrl: 'https://streaming-live.rtp.pt/liveradio/antena180a/playlist.m3u8?DVR',
    imageUrl: 'https://picsum.photos/id/11/400/400',
    description: 'A rádio pública portuguesa. Informação, cultura e desporto.',
    category: 'Notícias',
    websiteUrl: 'https://www.rtp.pt/play/direto/antena1'
  },
  {
    id: 'antena_2_pt',
    name: 'Antena 2 (RTP)',
    region: 'Portugal',
    streamUrl: 'https://streaming-live.rtp.pt/liveradio/antena280a/playlist.m3u8?DVR',
    imageUrl: 'https://picsum.photos/id/13/400/400',
    description: 'Música clássica e cultura erudita.',
    category: 'Clássica'
  },
  {
    id: 'antena_3_pt',
    name: 'Antena 3 (RTP)',
    region: 'Portugal',
    streamUrl: 'https://streaming-live.rtp.pt/liveradio/antena380a/playlist.m3u8?DVR',
    imageUrl: 'https://picsum.photos/id/14/400/400',
    description: 'A voz da nova música portuguesa.',
    category: 'Música Alternativa'
  },
  {
    id: 'sic_noticias_audio',
    name: 'SIC Notícias (Áudio)',
    region: 'Portugal',
    streamUrl: 'https://d277k9d1h9dro4.cloudfront.net/out/v1/293e7c3464824cbd8818ab8e49dc5fe9/index.m3u8',
    imageUrl: 'https://picsum.photos/id/15/400/400',
    description: 'Emissão contínua da SIC Notícias em tempo real.',
    category: 'Notícias'
  },
  {
    id: 'radio_comercial',
    name: 'Rádio Comercial',
    region: 'Portugal',
    streamUrl: 'https://stream.bauermedia.pt/comercial.mp3',
    imageUrl: 'https://picsum.photos/id/105/400/400',
    description: 'O melhor mix de música de Portugal.',
    category: 'Música'
  },
  {
    id: 'rfm_pt',
    name: 'RFM',
    region: 'Portugal',
    streamUrl: 'https://radio.rfm.pt/rfm.mp3',
    imageUrl: 'https://picsum.photos/id/12/400/400',
    description: 'Só grandes músicas e entretenimento.',
    category: 'Música'
  },
  {
    id: 'm80_radio',
    name: 'M80 Rádio',
    region: 'Portugal',
    streamUrl: 'https://stream.bauermedia.pt/m80.mp3',
    imageUrl: 'https://picsum.photos/id/106/400/400',
    description: 'Os grandes sucessos dos anos 70, 80 e 90.',
    category: 'Música 80s'
  },
  {
    id: 'renascenca_pt',
    name: 'Rádio Renascença',
    region: 'Portugal',
    streamUrl: 'https://s3.voscast.com:10217/stream',
    imageUrl: 'https://picsum.photos/id/10/400/400',
    description: 'Informação de confiança e entretenimento familiar.',
    category: 'Geral'
  },
  // --- PALOP ---
  {
    id: 'rm_mocambique',
    name: 'Rádio Moçambique',
    region: 'PALOP',
    streamUrl: 'https://stream.zeno.fm/5f7qv5w5u9duv',
    imageUrl: 'https://picsum.photos/id/111/400/400',
    description: 'Emissora pública de Moçambique.',
    category: 'Notícias'
  },
  {
    id: 'rcv_caboverde',
    name: 'RCV - Rádio de Cabo Verde',
    region: 'PALOP',
    streamUrl: 'https://stream.zeno.fm/462s7mzhv6duv',
    imageUrl: 'https://picsum.photos/id/112/400/400',
    description: 'Rádio pública de Cabo Verde.',
    category: 'Notícias'
  },
  // --- BRASIL ---
  {
    id: 'cbn_sp',
    name: 'CBN São Paulo',
    region: 'Brasil',
    streamUrl: 'https://midia.cbn.globo.com/cbn/saopaulo/saopaulo.m3u8',
    imageUrl: 'https://picsum.photos/id/201/400/400',
    description: 'A rádio que toca notícia em tempo real.',
    category: 'Notícias'
  },
  {
    id: 'jovem_pan_fm',
    name: 'Jovem Pan FM',
    region: 'Brasil',
    streamUrl: 'https://icecast-jovempan.akamaized.net/jpfm_mp3',
    imageUrl: 'https://picsum.photos/id/202/400/400',
    description: 'Hits, entretenimento e informação do Brasil.',
    category: 'Música & Info'
  },
  {
    id: 'band_news_fm_sp',
    name: 'BandNews FM SP',
    region: 'Brasil',
    streamUrl: 'https://bandnewsfm.band.com.br/stream/fm_sao_paulo.m3u8',
    imageUrl: 'https://picsum.photos/id/203/400/400',
    description: 'Em 20 minutos, tudo pode mudar.',
    category: 'Notícias'
  },
  {
    id: 'nova_brasil_fm',
    name: 'NovaBrasil FM',
    region: 'Brasil',
    streamUrl: 'https://streaming.novabrasilfm.com.br/novabrasil.mp3',
    imageUrl: 'https://picsum.photos/id/204/400/400',
    description: 'A rádio da moderna MPB.',
    category: 'Música (MPB)'
  }
];

export const CURATED_CHANNELS: PodcastChannel[] = [
  {
    id: 'rtp_prova_oral',
    title: 'Prova Oral',
    author: 'RTP / Antena 3',
    feedUrl: 'https://www.rtp.pt/play/rss/podcast/programa/1025',
    imageUrl: 'https://picsum.photos/id/26/400/400',
    category: 'Cultura, Arte e Entretenimento',
    language: 'PT',
    country: 'Portugal',
    description: 'Conversas descontraídas e entrevistas sobre cultura, sociedade e atualidade.'
  },
  {
    id: 'sic_expresso_manha',
    title: 'Expresso da Manhã',
    author: 'SIC Notícias / Expresso',
    feedUrl: 'https://feeds.simplecast.com/expresso-da-manha',
    imageUrl: 'https://picsum.photos/id/24/400/400',
    category: 'Notícias',
    language: 'PT',
    country: 'Portugal',
    description: 'O briefing diário de notícias de Portugal e do mundo.'
  },
  {
    id: 'rfi_africa_pt',
    title: 'África Agora',
    author: 'RFI em Português',
    feedUrl: 'https://br.rfi.fr/africa/rss',
    imageUrl: 'https://picsum.photos/id/31/400/400',
    category: 'Geopolítica',
    language: 'PT',
    country: 'Angola',
    description: 'Análise geopolítica, economia e sociedade em Angola e no continente africano.'
  },
  {
    id: 'cbn_mundo_corporativo',
    title: 'Mundo Corporativo',
    author: 'CBN',
    feedUrl: 'https://cbn.globo.com/podcasts/rss',
    imageUrl: 'https://picsum.photos/id/42/400/400',
    category: 'Negócios e Economia',
    language: 'PT',
    country: 'Brasil',
    description: 'Liderança, gestão e tendências económicas com executivos e especialistas.'
  },
  {
    id: 'npr_short_wave',
    title: 'Short Wave',
    author: 'NPR',
    feedUrl: 'https://feeds.npr.org/510351/podcast.xml',
    imageUrl: 'https://picsum.photos/id/55/400/400',
    category: 'Ciências Fundamentais',
    language: 'EN',
    country: 'Internacional',
    description: 'New discoveries, everyday mysteries, and the science behind the headlines.'
  }
];

export const SEED_EPISODES: PodcastEpisode[] = [
  {
    id: 'ep_seed_1',
    title: 'Inteligência Artificial no dia a dia em Angola e Portugal',
    description: 'Debate prático sobre como equipas independentes em Luanda, Lisboa e São Paulo estão a adotar IA local com foco em privacidade e produtividade.',
    creatorName: 'Expresso da Manhã',
    creatorAvatar: 'https://picsum.photos/id/24/400/400',
    channelId: 'sic_expresso_manha',
    feedUrl: 'https://feeds.simplecast.com/expresso-da-manha',
    topic: 'Tecnologia e Inovação',
    language: 'PT',
    country: 'Portugal',
    audioUrl: 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3',
    fullDuration: '06:12',
    fullDurationMs: 372000,
    publishedAt: '2026-12-20',
    chapters: [
      { title: 'Abertura e contexto lusófono', startTimeMs: 0, shortSummary: 'Panorama atual em PT e AO.' },
      { title: 'Privacidade e chaves próprias (BYOK)', startTimeMs: 110000, shortSummary: 'Porque os dados ficam locais.' },
      { title: 'Casos práticos em redações', startTimeMs: 240000, shortSummary: 'Transcrição e síntese rápida.' }
    ]
  },
  {
    id: 'ep_seed_2',
    title: 'Rotas comerciais e energia limpa na África Austral',
    description: 'Análise sobre infraestruturas, corredores logísticos em Angola e o papel das energias renováveis na transição regional.',
    creatorName: 'África Agora',
    creatorAvatar: 'https://picsum.photos/id/31/400/400',
    channelId: 'rfi_africa_pt',
    feedUrl: 'https://br.rfi.fr/africa/rss',
    topic: 'Geopolítica',
    language: 'PT',
    country: 'Angola',
    audioUrl: 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3',
    fullDuration: '07:05',
    fullDurationMs: 425000,
    publishedAt: '2026-12-18',
    chapters: [
      { title: 'Corredor do Lobito em destaque', startTimeMs: 0 },
      { title: 'Projetos solares e hídricos', startTimeMs: 180000 }
    ]
  },
  {
    id: 'ep_seed_3',
    title: 'Tendências de produto e foco no utilizador em 2027',
    description: 'Como construir aplicações multiplataforma simples, acessíveis e resilientes sem sacrificar velocidade.',
    creatorName: 'Mundo Corporativo',
    creatorAvatar: 'https://picsum.photos/id/42/400/400',
    channelId: 'cbn_mundo_corporativo',
    feedUrl: 'https://cbn.globo.com/podcasts/rss',
    topic: 'Negócios e Economia',
    language: 'PT',
    country: 'Brasil',
    audioUrl: 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3',
    fullDuration: '05:44',
    fullDurationMs: 344000,
    publishedAt: '2026-12-16'
  },
  {
    id: 'ep_seed_4',
    title: 'Bastidores da nova música lusófona',
    description: 'Conversa aberta sobre produção independente, rádio pública e a circulação cultural entre Luanda, Lisboa e Cabo Verde.',
    creatorName: 'Prova Oral',
    creatorAvatar: 'https://picsum.photos/id/26/400/400',
    channelId: 'rtp_prova_oral',
    feedUrl: 'https://www.rtp.pt/play/rss/podcast/programa/1025',
    topic: 'Cultura, Arte e Entretenimento',
    language: 'PT',
    country: 'Portugal',
    audioUrl: 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3',
    fullDuration: '05:53',
    fullDurationMs: 353000,
    publishedAt: '2026-12-14'
  },
  {
    id: 'ep_seed_5',
    title: 'How Deep Space Audio Reveals Hidden Stars',
    description: 'Acoustic sonification helps astrophysicists hear subtle patterns across massive telescopic datasets.',
    creatorName: 'Short Wave',
    creatorAvatar: 'https://picsum.photos/id/55/400/400',
    channelId: 'npr_short_wave',
    feedUrl: 'https://feeds.npr.org/510351/podcast.xml',
    topic: 'Ciências Fundamentais',
    language: 'EN',
    country: 'Internacional',
    audioUrl: 'https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3',
    fullDuration: '05:53',
    fullDurationMs: 353000,
    publishedAt: '2026-12-12'
  }
];

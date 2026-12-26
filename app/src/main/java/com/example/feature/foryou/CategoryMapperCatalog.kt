package com.example.feature.foryou

internal object CategoryMapperCatalog {
    val guaranteedForYouChips: List<String> = listOf(
        "Todos",
        "Religião & Teologia",
        "Educação & Aprendizagem",
        "Aprender Inglês",
        "Aprender francês",
        "Educação & Crianças",
        "Finanças",
        "Tecnologia & Inovação",
        "Notícias & Atualidades",
        "Negócios & Empreendedorismo",
        "Saúde & Bem-Estar",
        "Sociedade & Cultura",
        "Comédia & Humor",
        "Desporto & Lazer",
        "True Crime & Mistério",
        "Música & Entretenimento"
    )

    val mapping = mapOf(
        "News" to "Notícias & Atualidades",
        "Politics" to "Notícias & Atualidades",
        "Current Events" to "Notícias & Atualidades",
        "Journalism" to "Notícias & Atualidades",
        "Technology" to "Tecnologia & Inovação",
        "Tecnologia" to "Tecnologia & Inovação",
        "Tech" to "Tecnologia & Inovação",
        "Software" to "Tecnologia & Inovação",
        "AI" to "Tecnologia & Inovação",
        "Business" to "Negócios & Empreendedorismo",
        "Entrepreneurship" to "Negócios & Empreendedorismo",
        "Marketing" to "Negócios & Empreendedorismo",
        "Finance" to "Finanças",
        "Personal Finance" to "Finanças",
        "Investing" to "Finanças",
        "Economy" to "Finanças",
        "Finanças" to "Finanças",
        "Society & Culture" to "Sociedade & Cultura",
        "History" to "Sociedade & Cultura",
        "Philosophy" to "Sociedade & Cultura",
        "Kids & Family" to "Educação & Crianças",
        "Children" to "Educação & Crianças",
        "Parenting" to "Educação & Crianças",
        "Educação & Crianças" to "Educação & Crianças",
        "Família & Crianças" to "Educação & Crianças",
        "Religion & Spirituality" to "Religião & Teologia",
        "Religião & Teologia" to "Religião & Teologia",
        "Religião & Espiritualidade" to "Religião & Teologia",
        "Christian" to "Religião & Teologia",
        "Christianity" to "Religião & Teologia",
        "Theology" to "Religião & Teologia",
        "Spirituality" to "Religião & Teologia",
        "Comedy" to "Comédia & Humor",
        "Humor" to "Comédia & Humor",
        "Aprender Inglês" to "Aprender Inglês",
        "Aprender Ingles" to "Aprender Inglês",
        "Learn English" to "Aprender Inglês",
        "Aprender francês" to "Aprender francês",
        "Aprender Francês" to "Aprender francês",
        "Aprender Frances" to "Aprender francês",
        "Learn French" to "Aprender francês",
        "Education" to "Educação & Aprendizagem",
        "Educação & Aprendizagem" to "Educação & Aprendizagem",
        "Educação & Ciência" to "Educação & Aprendizagem",
        "Language Learning" to "Educação & Aprendizagem",
        "Self-Improvement" to "Educação & Aprendizagem",
        "How To" to "Educação & Aprendizagem",
        "Science" to "Educação & Aprendizagem",
        "Sports" to "Desporto & Lazer",
        "Soccer" to "Desporto & Lazer",
        "Football" to "Desporto & Lazer",
        "True Crime" to "True Crime & Mistério",
        "Crime" to "True Crime & Mistério",
        "Mystery" to "True Crime & Mistério",
        "Health & Fitness" to "Saúde & Bem-Estar",
        "Mental Health" to "Saúde & Bem-Estar",
        "Wellness" to "Saúde & Bem-Estar",
        "Medicine" to "Saúde & Bem-Estar",
        "Music" to "Música & Entretenimento",
        "Entertainment" to "Música & Entretenimento",
        "Arts" to "Música & Entretenimento",
        "TV & Film" to "Música & Entretenimento",
        "Film" to "Música & Entretenimento"
    )

    val strictKeywordsByKey: Map<String, List<String>> = mapOf(
        "aprender_ingles" to listOf(
            "aprender ingles", "learn english", "learning english", "english learning",
            "aulas de ingles", "curso de ingles", "ingles para", "ingles basico",
            "ingles intermediario", "ingles avancado", "speak english", "english grammar",
            "english vocabulary", "english listening", "business english", "daily english",
            "bbc learning english", "esl", "efl", "toefl", "ielts", "fluencia em ingles",
            "ingles com", "ingles do zero", "apprendre l anglais", "apprendre anglais"
        ),
        "aprender_frances" to listOf(
            "aprender frances", "learn french", "learning french", "french learning",
            "aulas de frances", "curso de frances", "frances para", "frances basico",
            "frances intermediario", "frances avancado", "speak french", "parler francais",
            "apprendre le francais", "apprendre francais", "french grammar", "french vocabulary",
            "french listening", "daily french", "coffee break french", "innerfrench",
            "francais authentique", "francais facile", "rfi savoirs", "duolingo french",
            "fle", "delf", "dalf"
        ),
        "religiao" to listOf(
            "religiao", "teologia", "espiritualidade", "cristianismo", "christian", "biblia",
            "bible", "pregacao", "sermao", "evangelho", "fe", "igreja", "theology",
            "religion", "spirituality", "catolico", "gospel", "deus", "jesus", "islam", "buddhism"
        ),
        "educacao_criancas" to listOf(
            "crianca", "criancas", "infantil", "kids", "children", "family", "familia",
            "parenting", "parentalidade", "contos infantis", "historias infantis", "bedtime",
            "infantojuvenil", "pediatria escolar", "educacao infantil", "jeunesse", "enfants"
        ),
        "educacao_aprendizagem" to listOf(
            "educacao", "aprendizagem", "aprendisagem", "pedagogia", "ensino", "education",
            "learning", "course", "cursos", "ciencia", "science", "universidade", "idioma",
            "idiomas", "doutoramento", "e-learning", "didatico", "estudo", "self-improvement",
            "how to", "apprentissage", "formation", "pedagogy"
        ),
        "financas" to listOf(
            "financa", "financas", "investing", "investimento", "investimentos", "poupanca",
            "bolsa", "acoes", "mercado financeiro", "economia pessoal", "dinheiro", "finance",
            "personal finance", "wealth", "fintech", "crypto", "cripto", "orcamento", "patrimonio"
        ),
        "noticias" to listOf(
            "noticia", "noticias", "news", "politica", "atualidade", "atualidades",
            "jornalismo", "journalism", "current events", "geopolitica", "breaking", "actualite"
        ),
        "tecnologia" to listOf(
            "tecnologia", "tech", "software", "programacao", "inteligencia artificial",
            "ciberseguranca", "computacao", "robotica", "blockchain", "inovacao", "ia", "ai"
        ),
        "negocios" to listOf(
            "negocio", "negocios", "empreendedorismo", "business", "entrepreneurship",
            "marketing", "gestao", "lideranca", "startup", "startups", "carreira", "careers"
        ),
        "sociedade" to listOf(
            "cultura", "sociedade", "historia", "filosofia", "antropologia", "sociologia",
            "society", "history", "philosophy", "humanidades", "urbanismo", "literatura"
        ),
        "comedia" to listOf(
            "comedia", "humor", "comedy", "stand-up", "satira", "improv"
        ),
        "desporto" to listOf(
            "desporto", "esporte", "futebol", "lazer", "sports", "soccer", "football", "nba", "f1"
        ),
        "true_crime" to listOf(
            "true crime", "crime", "misterio", "mystery", "investigacao criminal", "policial"
        ),
        "saude" to listOf(
            "saude", "bem-estar", "wellness", "health", "fitness", "medicina", "nutricao",
            "saude mental", "mental health", "psicologia", "yoga", "meditacao", "meditation"
        ),
        "musica" to listOf(
            "musica", "entretenimento", "music", "entertainment", "cinema", "teatro",
            "series", "artes", "arts", "film", "canto", "coral", "fotografia"
        )
    )

    val orderedKeys: List<String> = listOf(
        "aprender_ingles",
        "aprender_frances",
        "educacao_criancas",
        "religiao",
        "financas",
        "educacao_aprendizagem",
        "noticias",
        "tecnologia",
        "negocios",
        "sociedade",
        "comedia",
        "desporto",
        "true_crime",
        "saude",
        "musica"
    )

    fun searchTermsForKey(key: String, fallbackCategory: String): CategorySearchSpec = when (key) {
        "aprender_ingles" -> CategorySearchSpec(
            canonicalCategory = "Aprender Inglês",
            ptTerms = listOf("aprender inglês podcast", "curso de inglês aulas"),
            enTerms = listOf("learn english podcast", "english learning esl"),
            frTerms = listOf("apprendre l'anglais podcast", "cours d'anglais")
        )
        "aprender_frances" -> CategorySearchSpec(
            canonicalCategory = "Aprender francês",
            ptTerms = listOf("aprender francês podcast", "curso de francês"),
            enTerms = listOf("learn french podcast", "french learning fle"),
            frTerms = listOf("apprendre le français podcast", "français facile rfi")
        )
        "religiao" -> CategorySearchSpec(
            canonicalCategory = "Religião & Teologia",
            ptTerms = listOf("religião teologia", "teologia cristianismo", "espiritualidade"),
            enTerms = listOf("religion theology", "christian theology"),
            frTerms = listOf("religion théologie", "spiritualité")
        )
        "educacao_aprendizagem" -> CategorySearchSpec(
            canonicalCategory = "Educação & Aprendizagem",
            ptTerms = listOf("educação aprendizagem", "pedagogia ensino", "ciência aprendizagem"),
            enTerms = listOf("education learning", "science education"),
            frTerms = listOf("éducation apprentissage", "pédagogie")
        )
        "educacao_criancas" -> CategorySearchSpec(
            canonicalCategory = "Educação & Crianças",
            ptTerms = listOf("histórias infantis crianças", "educação infantil família"),
            enTerms = listOf("kids family education", "children stories"),
            frTerms = listOf("enfants histoires éducation", "famille enfants")
        )
        "financas" -> CategorySearchSpec(
            canonicalCategory = "Finanças",
            ptTerms = listOf("finanças pessoais investimentos", "educação financeira"),
            enTerms = listOf("personal finance investing", "finance economy"),
            frTerms = listOf("finances personnelles investissement", "économie finance")
        )
        "tecnologia" -> CategorySearchSpec(
            canonicalCategory = "Tecnologia & Inovação",
            ptTerms = listOf("tecnologia inovação", "inteligência artificial programação"),
            enTerms = listOf("technology innovation", "artificial intelligence software"),
            frTerms = listOf("technologie innovation", "intelligence artificielle")
        )
        "noticias" -> CategorySearchSpec(
            canonicalCategory = "Notícias & Atualidades",
            ptTerms = listOf("notícias atualidades", "jornalismo geopolítica"),
            enTerms = listOf("daily news journalism", "world news"),
            frTerms = listOf("actualités journalisme", "nouvelles monde")
        )
        "negocios" -> CategorySearchSpec(
            canonicalCategory = "Negócios & Empreendedorismo",
            ptTerms = listOf("negócios empreendedorismo", "gestão marketing"),
            enTerms = listOf("business entrepreneurship", "startup management"),
            frTerms = listOf("entrepreneuriat affaires", "gestion marketing")
        )
        "saude" -> CategorySearchSpec(
            canonicalCategory = "Saúde & Bem-Estar",
            ptTerms = listOf("saúde bem-estar", "medicina saúde mental"),
            enTerms = listOf("health wellness", "mental health medicine"),
            frTerms = listOf("santé bien-être", "santé mentale")
        )
        "sociedade" -> CategorySearchSpec(
            canonicalCategory = "Sociedade & Cultura",
            ptTerms = listOf("sociedade cultura história", "filosofia humanidades"),
            enTerms = listOf("society culture history", "philosophy"),
            frTerms = listOf("société culture histoire", "philosophie")
        )
        "comedia" -> CategorySearchSpec(
            canonicalCategory = "Comédia & Humor",
            ptTerms = listOf("comédia humor", "podcast humor"),
            enTerms = listOf("comedy humor"),
            frTerms = listOf("comédie humour")
        )
        "desporto" -> CategorySearchSpec(
            canonicalCategory = "Desporto & Lazer",
            ptTerms = listOf("desporto futebol", "esporte lazer"),
            enTerms = listOf("sports football"),
            frTerms = listOf("sport football")
        )
        "true_crime" -> CategorySearchSpec(
            canonicalCategory = "True Crime & Mistério",
            ptTerms = listOf("true crime mistério", "investigação criminal"),
            enTerms = listOf("true crime mystery"),
            frTerms = listOf("faits divers crime mystère")
        )
        "musica" -> CategorySearchSpec(
            canonicalCategory = "Música & Entretenimento",
            ptTerms = listOf("música entretenimento cinema", "teatro arte cultura"),
            enTerms = listOf("music entertainment film", "arts theater"),
            frTerms = listOf("musique divertissement cinéma", "théâtre arts")
        )
        else -> CategorySearchSpec(
            canonicalCategory = fallbackCategory,
            ptTerms = listOf(fallbackCategory),
            enTerms = listOf(fallbackCategory),
            frTerms = listOf(fallbackCategory)
        )
    }
}

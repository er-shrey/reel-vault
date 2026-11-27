package com.shrey.reelvault.core

/**
 * Rule-based categoriser (PRD 3.7). Kept free of Android and database types so a
 * local ML classifier can replace it later behind the same interface.
 */
interface Classifier {
    fun classify(caption: String?, hashtags: List<String>, audioTitle: String?): String
}

object Categories {
    const val OTHER = "Other"
    val all = listOf(
        "Technology", "Programming", "AI & Machine Learning", "Business", "Finance",
        "Education", "Science", "Architecture", "Interior Design", "Travel", "Food",
        "Fitness", "Fashion", "Entertainment", "Comedy", "Motivation", "Art & Design",
        "Nature", "Lifestyle", OTHER,
    )
}

object RuleCategorizer : Classifier {
    // Keyword lists match whole words in the caption and whole hashtags.
    // Hashtag hits count double since creators tag on purpose.
    private val rules: Map<String, List<String>> = mapOf(
        "Programming" to listOf("code", "coding", "coder", "programming", "programmer", "developer", "kotlin", "java",
            "python", "javascript", "typescript", "react", "android", "ios", "swift", "flutter", "sql", "api",
            "backend", "frontend", "fullstack", "github", "git", "leetcode", "dsa", "algorithm", "softwareengineer",
            "webdev", "webdevelopment", "100daysofcode", "devops", "linux"),
        "AI & Machine Learning" to listOf("ai", "artificialintelligence", "machinelearning", "ml", "chatgpt", "gpt",
            "llm", "claude", "gemini", "openai", "deeplearning", "neural", "prompt", "prompts", "genai",
            "midjourney", "automation", "agents", "aitools"),
        "Technology" to listOf("tech", "technology", "gadget", "gadgets", "smartphone", "iphone", "samsung", "laptop",
            "apple", "pc", "gaming", "setup", "techtips", "app", "apps", "software", "robot", "robotics", "drone",
            "electronics", "startup"),
        "Business" to listOf("business", "entrepreneur", "entrepreneurship", "startup", "marketing", "sales",
            "brand", "branding", "founder", "ceo", "sidehustle", "smallbusiness", "ecommerce", "freelance",
            "productivity", "leadership", "career", "linkedin"),
        "Finance" to listOf("finance", "money", "invest", "investing", "investment", "stocks", "stockmarket",
            "trading", "crypto", "bitcoin", "mutualfunds", "sip", "tax", "taxes", "savings", "budget",
            "personalfinance", "wealth", "realestate", "passiveincome"),
        "Education" to listOf("learn", "learning", "education", "study", "studytips", "exam", "upsc", "student",
            "students", "teacher", "lesson", "tutorial", "howto", "tips", "english", "language", "facts",
            "knowledge", "history", "geography"),
        "Science" to listOf("science", "physics", "chemistry", "biology", "space", "nasa", "astronomy", "universe",
            "experiment", "research", "scientist", "quantum", "math", "maths", "engineering"),
        "Architecture" to listOf("architecture", "architect", "building", "buildings", "skyscraper", "construction",
            "facade", "architecturelovers", "archdaily", "civilengineering", "urban", "structure"),
        "Interior Design" to listOf("interior", "interiors", "interiordesign", "homedecor", "decor", "kitchen",
            "bedroom", "livingroom", "bathroom", "furniture", "modularkitchen", "homedesign", "renovation",
            "homeinspo", "diy", "storage", "wardrobe", "lighting", "apartment", "home"),
        "Travel" to listOf("travel", "traveling", "travelling", "trip", "vacation", "holiday", "wanderlust",
            "explore", "tourism", "tourist", "beach", "mountains", "hiking", "trek", "trekking", "roadtrip",
            "backpacking", "itinerary", "visit", "destination", "hotel", "resort", "island", "caribbean"),
        "Food" to listOf("food", "foodie", "recipe", "recipes", "cooking", "cook", "baking", "chef", "dessert",
            "breakfast", "lunch", "dinner", "snack", "streetfood", "restaurant", "cafe", "coffee", "vegan",
            "vegetarian", "healthyfood", "delicious", "yummy", "homemade", "meal", "meals", "thanksgiving", "staples",
            "crops", "crop", "farm", "farming", "agriculture", "harvest", "fruit", "vegetables", "spices", "tea"),
        "Fitness" to listOf("fitness", "gym", "workout", "exercise", "yoga", "running", "run", "muscle",
            "bodybuilding", "cardio", "weightloss", "fatloss", "abs", "training", "strength", "calisthenics",
            "protein", "diet", "health", "healthy", "stretching"),
        "Fashion" to listOf("fashion", "style", "outfit", "ootd", "streetstyle", "menswear", "womenswear", "makeup",
            "beauty", "skincare", "hair", "hairstyle", "shoes", "sneakers", "dress", "saree", "jewellery",
            "jewelry", "grooming"),
        "Comedy" to listOf("comedy", "funny", "meme", "memes", "lol", "joke", "jokes", "humor", "humour",
            "prank", "standup", "relatable", "laugh", "fun", "sarcasm"),
        "Entertainment" to listOf("movie", "movies", "film", "cinema", "bollywood", "hollywood", "music", "song",
            "dance", "dancing", "singer", "concert", "netflix", "series", "anime", "celebrity", "trailer",
            "cover", "rap", "actor", "cricket", "football", "sports"),
        "Motivation" to listOf("motivation", "motivational", "inspiration", "inspirational", "mindset", "success",
            "discipline", "selfimprovement", "selfgrowth", "quotes", "quote", "goals", "hustle", "growth",
            "mentalhealth", "habits", "stoic", "stoicism"),
        "Art & Design" to listOf("art", "artist", "drawing", "painting", "sketch", "illustration", "design",
            "designer", "graphicdesign", "ui", "ux", "uidesign", "uxdesign", "animation", "motiongraphics",
            "typography", "logo", "3d", "blender", "photography", "photographer", "digitalart", "calligraphy"),
        "Nature" to listOf("nature", "wildlife", "animals", "animal", "birds", "ocean", "sea", "forest", "plants",
            "garden", "gardening", "flowers", "sunset", "landscape", "earth", "natgeo", "climate", "environment",
            "pets", "dog", "cat", "park", "parks", "nationalpark", "wilderness", "untamed", "wild", "canopy", "species",
            "monkey", "monkeys", "primates", "langurs", "jungle", "rainforest", "glacier", "volcano", "river", "lake",
            "conservation", "biodiversity", "habitat", "whale", "shark", "tiger", "lion", "elephant"),
        "Lifestyle" to listOf("lifestyle", "life", "vlog", "dayinmylife", "routine", "morningroutine", "family",
            "parenting", "wedding", "relationship", "minimalism", "selfcare", "aesthetic"),
    )

    private val lookup: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        rules.forEach { (cat, words) -> words.forEach { getOrPut(it) { mutableListOf() }.add(cat) } }
    }

    private val wordRegex = Regex("""[\p{L}\p{M}\p{N}]+""")

    override fun classify(caption: String?, hashtags: List<String>, audioTitle: String?): String {
        val score = HashMap<String, Int>()
        hashtags.forEach { tag ->
            lookup[tag.lowercase()]?.forEach { score.merge(it, 2, Int::plus) }
        }
        val text = listOfNotNull(caption, audioTitle).joinToString(" ").lowercase()
        // Strip hashtags from the caption so they aren't counted twice.
        val plain = text.replace(Regex("""#[\p{L}\p{M}\p{N}_]+"""), " ")
        wordRegex.findAll(plain).map { it.value }.distinct().forEach { word ->
            lookup[word]?.forEach { score.merge(it, 1, Int::plus) }
        }
        val best = score.maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }
            .thenBy { -Categories.all.indexOf(it.key) }) ?: return Categories.OTHER
        // A single incidental word isn't enough confidence.
        return if (best.value >= 2) best.key else Categories.OTHER
    }
}

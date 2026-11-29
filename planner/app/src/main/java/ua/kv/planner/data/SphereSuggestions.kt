package ua.kv.planner.data

import androidx.annotation.StringRes
import ua.kv.planner.R

data class SphereSuggestion(@StringRes val nameRes: Int, val emoji: String, val color: Long)

object SphereSuggestions {
    val typical = listOf(
        SphereSuggestion(R.string.sphere_work, "💼", 0xFF3F51B5),
        SphereSuggestion(R.string.sphere_family, "👨‍👩‍👧", 0xFFE91E63),
        SphereSuggestion(R.string.sphere_health, "💪", 0xFF4CAF50),
        SphereSuggestion(R.string.sphere_finance, "💰", 0xFFFFA000),
        SphereSuggestion(R.string.sphere_home, "🏡", 0xFF795548),
        SphereSuggestion(R.string.sphere_friends, "🤝", 0xFF00ACC1),
        SphereSuggestion(R.string.sphere_learning, "📚", 0xFF7E57C2),
        SphereSuggestion(R.string.sphere_rest, "🌴", 0xFF26A69A),
        SphereSuggestion(R.string.sphere_hobby, "🎨", 0xFFFF7043),
        SphereSuggestion(R.string.sphere_spirit, "🕊️", 0xFF90A4AE),
    )

    val creative = listOf(
        SphereSuggestion(R.string.sphere_adventures, "🧭", 0xFF00897B),
        SphereSuggestion(R.string.sphere_dreams, "✨", 0xFFAB47BC),
        SphereSuggestion(R.string.sphere_good_deeds, "💝", 0xFFEC407A),
        SphereSuggestion(R.string.sphere_detox, "📵", 0xFF546E7A),
        SphereSuggestion(R.string.sphere_calm, "🧘", 0xFF5C6BC0),
        SphereSuggestion(R.string.sphere_travel, "✈️", 0xFF039BE5),
        SphereSuggestion(R.string.sphere_small_joys, "☕", 0xFF8D6E63),
        SphereSuggestion(R.string.sphere_legacy, "🌳", 0xFF388E3C),
        SphereSuggestion(R.string.sphere_challenges, "🔥", 0xFFF4511E),
        SphereSuggestion(R.string.sphere_energy, "🔋", 0xFFC0CA33),
        SphereSuggestion(R.string.sphere_people, "👋", 0xFF26C6DA),
        SphereSuggestion(R.string.sphere_future_me, "🚀", 0xFF3949AB),
    )

    val colors = listOf(
        0xFF3F51B5, 0xFF1E88E5, 0xFF00ACC1, 0xFF26A69A, 0xFF43A047, 0xFFC0CA33,
        0xFFFFA000, 0xFFF4511E, 0xFFE53935, 0xFFEC407A, 0xFFAB47BC, 0xFF795548, 0xFF546E7A,
    )

    val emojis = listOf(
        "⭐", "💼", "👨‍👩‍👧", "❤️", "💪", "🏃", "🍎", "💰", "🏡", "🚗", "🤝", "📚", "🎓", "🌴",
        "🎨", "🎵", "📷", "🕊️", "🧘", "✈️", "🧭", "✨", "🔥", "🌳", "🐾", "🛠️", "💡", "🎯", "🚀", "☕",
    )
}

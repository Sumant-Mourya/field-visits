package com.ganakya.fieldvisits.account

/** What someone does in their company, which decides the side of the app they get. */
enum class Role(val id: String) {
    /** Sees everyone's visits and manages the team. */
    OWNER("owner"),

    /** Logs visits, and sees only their own. */
    AGENT("agent"),
    ;

    companion object {
        fun of(id: String?): Role? = entries.firstOrNull { it.id == id }
    }
}

/** Someone with a place in a company. */
data class Member(
    val uid: String,
    val name: String,
    val email: String,
    val role: Role,
    val companyId: String,
    val active: Boolean = true,
    /** "compulsory" or "optional" if the developer decided for this person how updates work. Usually null. */
    val update: String? = null,
)

/** Who is using the app right now. */
sealed interface Session {
    /** Not known yet: the app has just opened. */
    data object Loading : Session

    data object SignedOut : Session

    /** Has an account but no company: an owner who hasn't started theirs yet, or an agent whose team was deleted. */
    data class NoTeam(val email: String) : Session

    /** An agent the owner has removed. Their account stays, their access doesn't. */
    data class Removed(val member: Member) : Session

    data class SignedIn(val member: Member) : Session
}

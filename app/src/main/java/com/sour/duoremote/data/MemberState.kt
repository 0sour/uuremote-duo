// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject

enum class MemberTier(val label: String) {
    FREE("免费版"),
    VIP("VIP"),
    SVIP("SVIP"),
}

enum class MemberTrialStatus {
    NONE,
    AVAILABLE,
    ACTIVE,
    ENDED,
}

/**
 * UU account plan as exposed by `/api/v1/user/info`.
 *
 * The official payload uses `member_type`: 0 free, 1 personal VIP, 2 global VIP
 * (SVIP). Trial status is a separate enum: 0 available, 1 active, 2 ended.
 * Unknown payloads stay [known] = false so the UI can say "会员状态未知" instead
 * of pretending the account is free.
 */
data class MemberState(
    val tier: MemberTier = MemberTier.FREE,
    val trial: MemberTrialStatus = MemberTrialStatus.NONE,
    val expiresAt: Long? = null,
    val displayStatus: Int = 0,
    val additionalDesc: String? = null,
    val known: Boolean = false,
) {
    val isVip: Boolean
        get() = tier != MemberTier.FREE || trial == MemberTrialStatus.ACTIVE

    val label: String
        get() = when {
            trial == MemberTrialStatus.ACTIVE && tier == MemberTier.FREE -> "试用VIP"
            else -> tier.label
        }

    /** Null until the first successful fetch; avoids a misleading "免费版" flash. */
    val badgeLabel: String?
        get() = if (known) label else null

    val maxFps: Int
        get() = if (isVip) 144 else 30

    fun allowsFps(fps: Int): Boolean = fps <= maxFps

    fun allowsQuality(quality: String): Boolean =
        isVip || quality in FREE_QUALITIES

    fun allowsBitrate(mbps: Int): Boolean =
        isVip || mbps == 0

    /** Feature gates mirror the account page copy; unknown plans stay permissive. */
    fun allowsTrueColor(): Boolean = !known || isVip

    fun allowsHdr(): Boolean = !known || isVip

    fun allowsSuperScreen(): Boolean = !known || isVip

    fun allowsVirtualScreen(): Boolean = !known || isVip

    fun allowsScreenSwitch(): Boolean = !known || isVip

    /**
     * Connection-time view of the saved preferences. The saved values are never
     * overwritten, so an upgrade can restore 60/144 fps without a rewrite.
     *
     * An unknown schema (legacy 3.5.0 TV response, offline fetch) is left alone:
     * the host still enforces the real entitlement, and silently downgrading a
     * VIP account to 30 fps would be worse than an optimistic request.
     */
    fun effective(settings: DuoSettings): DuoSettings {
        if (!known) return settings
        val fps = settings.fps.coerceAtMost(maxFps)
        val quality = if (allowsQuality(settings.quality)) settings.quality else "hd"
        val bitrate = if (allowsBitrate(settings.bitrateMbps)) settings.bitrateMbps else 0
        return settings.copy(
            fps = fps,
            quality = quality,
            bitrateMbps = bitrate,
            trueColor = allowsTrueColor() && settings.trueColor,
            hdr = allowsHdr() && settings.hdr,
        )
    }

    companion object {
        private val FREE_QUALITIES = setOf("smooth", "standard", "hd")

        fun parse(info: JsonObject): MemberState {
            // The legacy TV 3.5.0 user-info payload has no member_type. Treat that
            // as "unknown" rather than free, otherwise every VIP account would be
            // clamped to 30 fps.
            if (!info.has("member_type")) return MemberState(known = false)
            val tier = when (info.intOrNull("member_type") ?: 0) {
                2 -> MemberTier.SVIP
                1 -> MemberTier.VIP
                else -> MemberTier.FREE
            }
            val trial = when (info.intOrNull("member_trial_status") ?: 0) {
                1 -> MemberTrialStatus.ACTIVE
                2 -> MemberTrialStatus.ENDED
                0 -> {
                    // A present-but-zero field means "available", but an absent field
                    // is just the legacy schema. Keep NONE in that case.
                    if (info.has("member_trial_status")) MemberTrialStatus.AVAILABLE
                    else MemberTrialStatus.NONE
                }
                else -> MemberTrialStatus.NONE
            }
            return MemberState(
                tier = tier,
                trial = trial,
                expiresAt = info.longOrNull("member_expired_at"),
                displayStatus = info.intOrNull("member_display_status") ?: 0,
                additionalDesc = info.stringOrNull("member_additional_desc"),
                known = true,
            )
        }

        private fun JsonObject.intOrNull(name: String): Int? {
            val value = get(name) ?: return null
            if (value.isJsonNull) return null
            return runCatching { value.asInt }.getOrNull()
                ?: runCatching { value.asString.toIntOrNull() }.getOrNull()
        }

        private fun JsonObject.longOrNull(name: String): Long? {
            val value = get(name) ?: return null
            if (value.isJsonNull) return null
            return runCatching { value.asLong }.getOrNull()
                ?: runCatching { value.asString.toLongOrNull() }.getOrNull()
        }

        private fun JsonObject.stringOrNull(name: String): String? {
            val value: JsonElement = get(name) ?: return null
            if (value.isJsonNull) return null
            return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
        }
    }
}

package com.focusguard.decision

import com.focusguard.model.ApprovalMode
import com.focusguard.model.StrictProtection

enum class ChangeOutcome { ALLOWED, LOCKED, NEEDS_APPROVAL }

/** Qué pasa con un cambio que debilita una protección: el modo estricto manda sobre las aprobaciones. */
object ChangeRule {
    fun decide(locked: Boolean, approvalRequired: Boolean): ChangeOutcome = when {
        locked -> ChangeOutcome.LOCKED
        approvalRequired -> ChangeOutcome.NEEDS_APPROVAL
        else -> ChangeOutcome.ALLOWED
    }
}

/** Qué cambios tiene que aprobar el compañero. [choices] es lo elegido en su panel para el modo que vale ahora. */
object PartnerRouting {
    /** Lo que se pide al compañero siempre que lo haya, se haya elegido lo que se haya elegido en las aprobaciones (además de todo `image_*`). */
    private val ALWAYS = setOf("admin_off", "sign_out", "parental_off", "partner_notices_off", "urge_sharing_off", "partner_panel")

    /** ¿El panel del compañero pide que el cambio de esta función pase por él? */
    fun areaProtected(actionKey: String, partnerActive: Boolean, choices: PartnerChoices): Boolean =
        partnerActive && PartnerArea.of(actionKey)?.let { it in choices.areas } == true

    /** ¿Una solicitud pedida ahora para esta acción iría al compañero? Una creada antes con un método más flojo ya no vale. */
    fun goesToPartner(actionKey: String, partnerActive: Boolean, parentalOn: Boolean, choices: PartnerChoices, configured: ApprovalMode): Boolean =
        partnerActive && (
            parentalOn || configured == ApprovalMode.PARTNER || StrictProtection.EDIT_LOCK in choices.protections ||
                areaProtected(actionKey, partnerActive, choices) || actionKey in ALWAYS || actionKey.startsWith("image_")
            )
}

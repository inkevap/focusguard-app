package com.focusguard.decision

import com.focusguard.model.ApprovalMode
import com.focusguard.model.ApprovalRequest
import com.focusguard.model.LockStyle
import com.focusguard.model.RemoteStatus
import com.focusguard.model.StrictConfig
import com.focusguard.model.StrictProtection
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartnerRoutingTest {
    private val nothing = PartnerChoices()

    private fun goes(key: String, active: Boolean = true, parental: Boolean = false, choices: PartnerChoices = nothing, mode: ApprovalMode = ApprovalMode.DELAY_24H) =
        PartnerRouting.goesToPartner(key, active, parental, choices, mode)

    @Test fun elInicioDelDiaProtegidoPorElPanelNoSeRestauraDeUnaCopia() {
        val choices = PartnerChoices(areas = setOf(PartnerArea.DAY_START))
        val protected = PartnerRouting.areaProtected("day_start", partnerActive = true, choices = choices)
        assertTrue(protected)
        val state = RestoreState(protected, false, NewAppsPolicy(), EmbeddedBrowserPolicy(), LockStyle(), StrictConfig(), true)
        assertNull(RestorePolicy.plan(BackupSnapshot(BackupSettings(dayStartMinute = 240)), state).dayStartMinute)
        assertFalse(PartnerRouting.areaProtected("day_start", partnerActive = false, choices = choices))
        assertFalse(PartnerRouting.areaProtected("day_start", partnerActive = true, choices = nothing))
    }

    @Test fun sinNadaQueLoMandeAlCompaneroNoVaAEl() {
        assertFalse(goes("dns_off"))
        assertFalse(goes("approval_mode"))
    }

    @Test fun sinCompaneroActivoNadaVaAEl() {
        assertFalse(goes("sign_out", active = false, parental = true, mode = ApprovalMode.PARTNER))
    }

    @Test fun vaAlCompaneroPorModoParentalProteccionDeEditarAreaOModoElegido() {
        assertTrue(goes("dns_off", parental = true))
        assertTrue(goes("dns_off", choices = PartnerChoices(protections = setOf(StrictProtection.EDIT_LOCK))))
        assertTrue(goes("dns_off", choices = PartnerChoices(areas = setOf(PartnerArea.DNS_FILTER))))
        assertTrue(goes("dns_off", mode = ApprovalMode.PARTNER))
    }

    @Test fun loQueSiempreApruebaElCompanero() {
        listOf(
            "admin_off", "sign_out", "parental_off", "partner_notices_off", "urge_sharing_off", "partner_panel",
            "image_private_off", "image_sensitivity", "image_probe_off", "image_vigilance", "image_adaptive",
        ).forEach { assertTrue(goes(it), it) }
    }

    private fun request(id: Long, mode: ApprovalMode = ApprovalMode.PARTNER, remoteId: String? = null, remote: RemoteStatus = RemoteStatus.NOT_SENT, key: String = "dns_off") =
        ApprovalRequest(id, key, 1, mode, Instant.EPOCH, phraseIndex = 0, remoteId = remoteId, remote = remote)

    @Test fun soloEsperaEnvioLaSolicitudAlCompaneroQueNoHaSalido() {
        assertTrue(Approvals.awaitsSending(request(1)))
        assertFalse(Approvals.awaitsSending(request(1, remoteId = "r", remote = RemoteStatus.WAITING)))
        assertFalse(Approvals.awaitsSending(request(1, mode = ApprovalMode.DELAY_24H)))
    }

    @Test fun alSustituirUnaSolicitudEnviadaSeRetiraLaDelServidor() {
        val sent = request(1, remoteId = "r1", remote = RemoteStatus.WAITING)
        val others = listOf(request(2, remoteId = "r2", remote = RemoteStatus.WAITING, key = "otra"))
        assertEquals(listOf(sent), Approvals.replacedOnServer(others + sent, request(3)))
        // La que se reutiliza, la que no salió y la ya resuelta no hay que retirarlas.
        assertTrue(Approvals.replacedOnServer(listOf(sent), sent).isEmpty())
        assertTrue(Approvals.replacedOnServer(listOf(request(1)), request(3)).isEmpty())
        assertTrue(Approvals.replacedOnServer(listOf(sent.copy(remote = RemoteStatus.REJECTED)), request(3)).isEmpty())
    }
}

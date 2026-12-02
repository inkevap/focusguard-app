import type { Db } from "./db.js";
import { DAY, HOUR, HttpError, limit, type Deps } from "./http.js";
import { inviteProblem, lockLivePartners, sendInvite } from "./invites.js";
import { enqueueMail } from "./mailqueue.js";
import { requestMail } from "./mails.js";
import { tidy } from "./notices.js";
import { consumeToken, issueToken, peekToken, spendBySubject } from "./tokens.js";
import { getUser } from "./users.js";

export const REQUEST_TTL_MS = 48 * HOUR;
/** Solicitudes que puede crear un usuario cada 24 horas, vengan de la ruta que vengan. */
const REQUESTS_PER_DAY = 5;
/** Holgado: caben enteros el resumen del teléfono (200) y el del servidor con un correo largo. */
const SUMMARY_MAX = 400;

export type RequestStatus = "pendiente" | "aprobada" | "rechazada" | "caducada" | "cancelada";
export type Decision = "approve" | "reject";

/** Acciones que decide y aplica el servidor al aprobarse (no hay nada que aplicar en el teléfono). */
export type ServerAction = "partner_remove" | "partner_add";

interface ApprovedRequest {
  userId: string;
  partnerId: string;
  detail: Record<string, unknown>;
}

/**
 * Cada efecto devuelve las solicitudes ajenas que dejó canceladas, para avisar a sus teléfonos, o `null` si ya no se podía aplicar
 * (y entonces no ha cambiado nada).
 */
const serverEffects: Record<ServerAction, (deps: Deps, tx: Db, request: ApprovedRequest, now: Date) => Promise<string[] | null>> = {
  partner_remove: (_, tx, r, now) => revokePartner(tx, r.partnerId, now),
  // Pueden haber pasado hasta 48 horas: se vuelve a comprobar todo antes de escribir nada.
  partner_add: async (deps, tx, r, now) => {
    const email = String(r.detail.email);
    const live = await lockLivePartners(tx, r.userId, now);
    if (!live.some((p) => p.status === "aceptado") || inviteProblem(live, email)) return null;
    const user = await getUser(tx, r.userId);
    await sendInvite(deps, tx, r.userId, user.email, email, now);
    return [];
  },
};

/** Una pendiente cuya hora pasó cuenta como caducada aunque el trabajo que la marca aún no haya corrido. */
export function effectiveStatus(row: { status: RequestStatus; expires_at: Date }, now: Date): RequestStatus {
  return row.status === "pendiente" && row.expires_at <= now ? "caducada" : row.status;
}

/** Da de baja al compañero y deja sin efecto todo lo que dependía de él: invitaciones y solicitudes pendientes con sus enlaces. */
export async function revokePartner(tx: Db, partnerId: string, now: Date): Promise<string[]> {
  await tx.query("UPDATE partners SET status = 'revocado', revoked_at = $2 WHERE id = $1", [partnerId, now]);
  // Antes que los enlaces se bloquean las solicitudes que se van a tocar, en el mismo orden que al responder una: así no se esperan mutuamente.
  const touched = await tx.query<{ id: string }>(
    `SELECT id FROM requests WHERE status = 'pendiente' AND (partner_id = $1
       OR id IN (SELECT subject_id FROM tokens WHERE purpose = 'request_respond' AND partner_id = $1 AND used_at IS NULL))
     ORDER BY id FOR UPDATE`,
    [partnerId],
  );
  // Se anulan la invitación y los enlaces de respuesta de este compañero; los de los demás compañeros siguen valiendo.
  await tx.query(
    `UPDATE tokens SET used_at = $2 WHERE used_at IS NULL AND (
       (purpose = 'partner_confirm' AND subject_id = $1)
       OR (purpose = 'request_respond' AND partner_id = $1))`,
    [partnerId, now],
  );
  // Una solicitud sigue viva si otro compañero aceptado conserva un enlace válido para ella, y pasa a él. Si nadie lo tiene (era solo de
  // este compañero, el otro llegó después o ya la rechazó) se cancela.
  await tx.query(
    `UPDATE requests r SET partner_id = COALESCE((
       SELECT p.id FROM tokens t JOIN partners p ON p.id = t.partner_id AND p.status = 'aceptado'
        WHERE t.purpose = 'request_respond' AND t.subject_id = r.id AND t.used_at IS NULL AND t.expires_at > $2
        ORDER BY p.confirmed_at, p.id LIMIT 1), r.partner_id)
     WHERE r.partner_id = $1 AND r.status = 'pendiente'`,
    [partnerId, now],
  );
  // Caen las que siguen a su nombre (nadie más tiene enlace) y las de otro en las que el suyo era el último que quedaba.
  const cancelled = await tx.query<{ id: string }>(
    `UPDATE requests r SET status = 'cancelada', resolved_at = $2 WHERE r.status = 'pendiente' AND (r.partner_id = $1 OR (
       r.id = ANY($3::uuid[]) AND r.expires_at > $2
       AND NOT EXISTS (SELECT 1 FROM tokens t WHERE t.purpose = 'request_respond' AND t.subject_id = r.id AND t.used_at IS NULL AND t.expires_at > $2)))
     RETURNING id`,
    [partnerId, now, touched.map((r) => r.id)],
  );
  for (const r of cancelled) await spendBySubject(tx, "request_respond", r.id, now);
  return cancelled.map((r) => r.id);
}

export interface NewRequest {
  userId: string;
  deviceId: string | null;
  /** Si se indica, la solicitud es solo de ese compañero (por ejemplo quitarle a él); si no, la reciben todos los que aceptaron y basta con que uno responda. */
  partnerId?: string;
  origin: { actionType: number } | { serverAction: ServerAction };
  summary: string;
  detail?: Record<string, unknown>;
}

/** Crea la solicitud, su token de respuesta y el correo al compañero, todo en la transacción dada. */
export async function createRequest(deps: Deps, tx: Db, r: NewRequest) {
  const now = deps.now();
  const expiresAt = new Date(now.getTime() + REQUEST_TTL_MS);
  // Se bloquea la fila del compañero: si se está dando de baja a la vez, una de las dos espera a la otra y no queda una solicitud viva para un ex compañero.
  const partners = await tx.query<{ id: string; email: string }>(
    "SELECT id, email FROM partners WHERE user_id = $1 AND status = 'aceptado' AND ($2::uuid IS NULL OR id = $2) ORDER BY confirmed_at, id FOR SHARE",
    [r.userId, r.partnerId ?? null],
  );
  const partner = partners[0];
  if (!partner) throw new HttpError(409, "Aún no tienes un compañero que haya aceptado");
  // El cupo se gasta aquí, pasadas todas las comprobaciones: lo que se rechaza no cuenta.
  limit(deps, `request-user:${r.userId}`, REQUESTS_PER_DAY, DAY);
  const summary = tidy(r.summary, SUMMARY_MAX);
  const [row] = await tx.query<{ id: string }>(
    `INSERT INTO requests (user_id, device_id, partner_id, action_type, server_action, summary, detail, status, created_at, expires_at)
     VALUES ($1,$2,$3,$4,$5,$6,$7,'pendiente',$8,$9) RETURNING id`,
    [
      r.userId,
      r.deviceId,
      partner.id,
      "actionType" in r.origin ? r.origin.actionType : null,
      "serverAction" in r.origin ? r.origin.serverAction : null,
      summary,
      JSON.stringify(r.detail ?? {}),
      now,
      expiresAt,
    ],
  );
  const id = row!.id;
  const [info] = await tx.query<{ user_email: string; device_name: string | null }>(
    "SELECT u.email AS user_email, d.name AS device_name FROM users u LEFT JOIN devices d ON d.id = $2 WHERE u.id = $1",
    [r.userId, r.deviceId],
  );
  // Cada compañero recibe su propio enlace; el primero que responde decide y el resto dejan de valer.
  for (const p of partners) {
    const token = await issueToken(tx, "request_respond", r.userId, REQUEST_TTL_MS, now, id, p.id);
    await enqueueMail(
      tx,
      requestMail(deps.config, { to: p.email, user: info!.user_email, device: info!.device_name ?? "cuenta", summary, expiresAt, token }),
      now,
    );
  }
  return { id, expiresAt };
}

/**
 * El compañero responde con el enlace del correo. Devuelve a quién avisar, o `null` si el enlace ya no vale. `applied` es `false` si se
 * aprobó un cambio del servidor que ya no se podía aplicar: la solicitud queda cancelada.
 */
export async function resolveRequest(deps: Deps, tx: Db, token: string, decision: Decision): Promise<{ userId: string; requestIds: string[]; applied: boolean } | null> {
  const now = deps.now();
  const seen = await peekToken(tx, "request_respond", token, now);
  if (!seen?.subjectId) return null;
  // Las respuestas a una misma solicitud van de una en una: si no, dos rechazos a la vez se ven pendientes el uno al otro y no la cierra
  // ninguno. Se bloquea antes de tocar ningún enlace para que dos respuestas no se queden esperándose.
  await tx.query("SELECT 1 FROM requests WHERE id = $1 FOR UPDATE", [seen.subjectId]);
  const owner = await consumeToken(tx, "request_respond", token, now);
  if (!owner?.subjectId) return null;
  // Un rechazo no cierra la solicitud mientras otro compañero pueda aún aprobarla: se cierra cuando todos rechazan o caduca.
  if (decision === "reject") {
    const [left] = await tx.query("SELECT 1 FROM tokens WHERE purpose = 'request_respond' AND subject_id = $1 AND used_at IS NULL AND expires_at > $2", [owner.subjectId, now]);
    if (left) return { userId: owner.userId, requestIds: [], applied: true };
  }
  const [r] = await tx.query<{ partner_id: string; server_action: ServerAction | null; detail: Record<string, unknown> }>(
    "UPDATE requests SET status = $2, resolved_at = $3 WHERE id = $1 AND status = 'pendiente' AND expires_at > $3 RETURNING partner_id, server_action, detail",
    [owner.subjectId, decision === "approve" ? "aprobada" : "rechazada", now],
  );
  if (!r) return null;
  // Ya decidió uno: los enlaces de los demás compañeros no valen.
  await spendBySubject(tx, "request_respond", owner.subjectId, now);
  const alsoCancelled =
    decision === "approve" && r.server_action
      ? await serverEffects[r.server_action](deps, tx, { userId: owner.userId, partnerId: r.partner_id, detail: r.detail }, now)
      : [];
  if (!alsoCancelled) await tx.query("UPDATE requests SET status = 'cancelada' WHERE id = $1", [owner.subjectId]);
  return { userId: owner.userId, requestIds: [owner.subjectId, ...(alsoCancelled ?? [])], applied: alsoCancelled !== null };
}

/** Marca como caducadas las pendientes vencidas y avisa a sus teléfonos. */
export async function expireRequests(deps: Pick<Deps, "db" | "push" | "now">): Promise<number> {
  const rows = await deps.db.query<{ id: string; user_id: string }>(
    "UPDATE requests SET status = 'caducada', resolved_at = expires_at WHERE status = 'pendiente' AND expires_at <= $1 RETURNING id, user_id",
    [deps.now()],
  );
  for (const r of rows) await deps.push.notifyUser(r.user_id, { type: "request_resolved", requestId: r.id });
  return rows.length;
}

const RETENTION_MS = 90 * DAY;

/** Historial: las solicitudes resueltas y los compañeros dados de baja se conservan 90 días. */
export async function purgeHistory(db: Db, now: Date): Promise<void> {
  const before = new Date(now.getTime() - RETENTION_MS);
  await db.query("DELETE FROM requests WHERE status <> 'pendiente' AND resolved_at <= $1", [before]);
  await db.query("DELETE FROM partners WHERE status = 'revocado' AND revoked_at <= $1", [before]);
}

import type { Db } from "./db.js";
import { DAY, type Deps } from "./http.js";
import { enqueueMail } from "./mailqueue.js";
import { partnerInviteMail } from "./mails.js";
import { issueToken } from "./tokens.js";

const INVITE_TTL_MS = 7 * DAY;

/** Cuántos compañeros (aceptados o con invitación pendiente) puede tener una cuenta. */
export const MAX_PARTNERS = 3;

export interface LivePartner {
  email: string;
  status: "pendiente" | "aceptado";
}

/** Los compañeros vivos de la cuenta, con la cuenta bloqueada: así dos invitaciones a la vez no se saltan el tope ni las demás reglas. */
export async function lockLivePartners(tx: Db, userId: string, now: Date): Promise<LivePartner[]> {
  await tx.query("SELECT 1 FROM users WHERE id = $1 FOR UPDATE", [userId]);
  // Una invitación sin aceptar cuyo enlace ya caducó no ocupa plaza ni impide volver a invitar a esa persona.
  await tx.query("UPDATE partners SET status = 'revocado' WHERE user_id = $1 AND status = 'pendiente' AND created_at <= $2", [userId, new Date(now.getTime() - INVITE_TTL_MS)]);
  return tx.query<LivePartner & Record<string, unknown>>("SELECT email, status FROM partners WHERE user_id = $1 AND status <> 'revocado'", [userId]);
}

/** Por qué no se puede invitar a `email` (ya en minúsculas), o `null` si se puede. */
export function inviteProblem(live: LivePartner[], email: string): "full" | "duplicate" | null {
  if (live.length >= MAX_PARTNERS) return "full";
  return live.some((p) => p.email.toLowerCase() === email) ? "duplicate" : null;
}

/** Crea la invitación, su enlace y el correo, y devuelve el id. Antes hay que pasar `inviteProblem` con la cuenta bloqueada. */
export async function sendInvite(deps: Pick<Deps, "config">, tx: Db, userId: string, inviter: string, email: string, now: Date): Promise<string> {
  const [row] = await tx.query<{ id: string }>("INSERT INTO partners (user_id, email, status, created_at) VALUES ($1,$2,'pendiente',$3) RETURNING id", [userId, email, now]);
  const id = row!.id;
  const token = await issueToken(tx, "partner_confirm", userId, INVITE_TTL_MS, now, id);
  await enqueueMail(tx, partnerInviteMail(deps.config, email, inviter, token), now);
  return id;
}

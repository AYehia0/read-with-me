import type { WorkerEnv } from "./env";

/**
 * Deletes the Supabase Auth user. Every database row that belongs to the user
 * (profile, rooms, memberships, books, comments, strokes, invitations) cascades
 * from auth.users. The secret key is required, so this runs in the Worker only.
 */
export async function deleteAuthUser(env: WorkerEnv, userId: string): Promise<void> {
  const baseUrl = env.SUPABASE_URL.replace(/\/$/, "");
  const response = await fetch(
    `${baseUrl}/auth/v1/admin/users/${encodeURIComponent(userId)}`,
    {
      method: "DELETE",
      headers: {
        apikey: env.SUPABASE_SECRET_KEY,
        Authorization: `Bearer ${env.SUPABASE_SECRET_KEY}`,
      },
    },
  );
  if (response.ok) return;
  if (response.status === 404) return;
  const message = (await response.text()).slice(0, 300);
  throw new Error(`Supabase user deletion failed (${response.status}): ${message}`);
}

-- Room settings belong to the room creator (reading_rooms.created_by).
-- Every other member gets the permissions the creator grants.
-- The role column stays for display only.

ALTER TABLE public.room_members
    ADD COLUMN IF NOT EXISTS can_add_books BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS can_remove_books BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS can_annotate BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE public.room_invitations
    ADD COLUMN IF NOT EXISTS can_add_books BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS can_remove_books BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS can_annotate BOOLEAN NOT NULL DEFAULT false;

-- Members who were owners keep the annotation ability they had before.
UPDATE public.room_members
SET can_annotate = true
WHERE role = 'owner' AND can_annotate = false;

-- The creator always has every permission.
UPDATE public.room_members AS rm
SET can_add_books = true,
    can_remove_books = true,
    can_annotate = true
FROM public.reading_rooms AS r
WHERE r.id = rm.room_id
  AND rm.user_id = r.created_by;

CREATE OR REPLACE FUNCTION public.respond_room_invitation(
    p_invitation_id UUID,
    p_user_id UUID,
    p_action TEXT
)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    invitation public.room_invitations;
    target_user_id UUID;
BEGIN
    IF p_action NOT IN ('accepted', 'declined') THEN
        RAISE EXCEPTION 'Invalid invitation action';
    END IF;

    SELECT *
    INTO invitation
    FROM public.room_invitations
    WHERE id = p_invitation_id AND status = 'pending'
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Invitation is no longer pending';
    END IF;

    IF invitation.request_type = 'username_invite' THEN
        IF invitation.invitee_id IS DISTINCT FROM p_user_id THEN
            RAISE EXCEPTION 'Only the invited user can respond';
        END IF;
        target_user_id := p_user_id;
    ELSE
        IF NOT EXISTS (
            SELECT 1
            FROM public.reading_rooms
            WHERE id = invitation.room_id
              AND created_by = p_user_id
        ) THEN
            RAISE EXCEPTION 'Only the room creator can approve join requests';
        END IF;
        target_user_id := invitation.inviter_id;
    END IF;

    IF p_action = 'accepted' THEN
        INSERT INTO public.room_members (
            room_id,
            user_id,
            role,
            can_add_books,
            can_remove_books,
            can_annotate
        )
        VALUES (
            invitation.room_id,
            target_user_id,
            'member',
            invitation.can_add_books,
            invitation.can_remove_books,
            invitation.can_annotate
        )
        ON CONFLICT (room_id, user_id) DO NOTHING;
    END IF;

    UPDATE public.room_invitations
    SET status = p_action, responded_at = now()
    WHERE id = invitation.id;
END;
$$;

REVOKE ALL ON FUNCTION public.respond_room_invitation(UUID, UUID, TEXT)
    FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.respond_room_invitation(UUID, UUID, TEXT) TO service_role;

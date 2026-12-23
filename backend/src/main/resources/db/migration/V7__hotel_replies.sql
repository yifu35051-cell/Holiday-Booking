-- A local copy needs no external transport. M and N refer to different parent tables.
ALTER TABLE mail_message
    DROP CHECK ck_mail_state,
    ADD COLUMN notification_reply_id BIGINT NULL,
    ADD CONSTRAINT fk_reply_notification FOREIGN KEY (notification_reply_id)
        REFERENCES notification_task(id),
    ADD CONSTRAINT ck_mail_one_parent CHECK (notification_reply_id IS NULL OR reply_to_id IS NULL),
    ADD CONSTRAINT ck_mail_delivery CHECK
        (state IN ('READY','RETRY','SENDING','SENT','SIMULATED','UNKNOWN','FAILED','INTERNAL'));

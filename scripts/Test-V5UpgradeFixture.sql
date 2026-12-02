-- Synthetic data only. Apply to a fresh V5 acceptance database with @fixture_hash set.
-- The historic MOCK transaction intentionally has no corresponding wallet debit.
SET NAMES utf8mb4;
START TRANSACTION;
SET @history_time = TIMESTAMP('2025-03-01 09:00:00');
INSERT INTO user_account (id,created_at,updated_at,email,password_hash,display_name,role,enabled)
VALUES (501,@history_time,@history_time,'legacy-v5@example.test',@fixture_hash,'历史验收顾客','CUSTOMER',TRUE),
       (502,@history_time,@history_time,'legacy-staff@example.test',@fixture_hash,'历史验收员工','STAFF',TRUE);
INSERT INTO room_type (id,created_at,updated_at,name,description,capacity,base_price,active)
VALUES (501,@history_time,@history_time,'历史园景房','V5 migration fixture',2,320.00,TRUE);
INSERT INTO room (id,created_at,updated_at,room_type_id,number,active)
VALUES (501,@history_time,@history_time,501,'V5-501',TRUE);
INSERT INTO booking_quote (id,created_at,updated_at,user_id,snapshot,expires_at,consumed_at)
VALUES (501,@history_time,@history_time,501,'{}',@history_time,@history_time);
INSERT INTO booking (id,created_at,updated_at,user_id,quote_id,check_in,check_out,total_amount,
                     contact_name,contact_email,contact_phone,status,expires_at,confirmed_at)
VALUES (501,@history_time,@history_time,501,501,'2025-03-08','2025-03-09',320.00,
        '历史验收顾客','legacy-v5@example.test','13800000000','CONFIRMED',@history_time,@history_time);
INSERT INTO booking_revision (id,booking_id,revision_number,discount_ratio,total_amount,created_at)
VALUES (501,501,1,1.0000,320.00,@history_time);
INSERT INTO booking_room (id,revision_id,room_id,room_number,room_type_id,room_type_name,guests,total_amount)
VALUES (501,501,501,'V5-501',501,'历史园景房',2,320.00);
INSERT INTO booking_nightly_price (booking_room_id,stay_date,base_price,payable_price)
VALUES (501,'2025-03-08',320.00,320.00);
INSERT INTO room_night (room_id,stay_date,state,booking_id)
VALUES (501,'2025-03-08','BOOKED',501);
INSERT INTO payment_order (id,created_at,updated_at,user_id,booking_id,amount,currency,expires_at,status)
VALUES (501,@history_time,@history_time,501,501,320.00,'CNY',@history_time,'SUCCEEDED');
INSERT INTO payment_attempt (id,created_at,updated_at,payment_order_id,out_trade_no,method,provider,
                             status,provider_trade_no,paid_at)
VALUES (501,@history_time,@history_time,501,'V5-TEST-501','Alipay','MOCK','SUCCEEDED','MOCKV5TEST501',@history_time);
UPDATE payment_order SET successful_attempt_id=501 WHERE id=501;
INSERT INTO mock_payment (out_trade_no,method,amount,state,expires_at,trade_no,paid_at)
VALUES ('V5-TEST-501','Alipay',320.00,'PAID',@history_time,'MOCKV5TEST501',@history_time);
INSERT INTO sandbox_wallet (user_id,balance) VALUES (501,1000.00);
INSERT INTO sandbox_wallet_entry (id,user_id,kind,reference_no,amount,balance_after,created_at)
VALUES (501,501,'CREDIT','V5-TEST-CREDIT',1000.00,1000.00,@history_time);
INSERT INTO notification_task (id,booking_id,revision_number,task_type,recipient,subject,body,
                               due_at,state,attempts,created_at,delivered_at)
VALUES (501,501,1,'CONFIRMATION','legacy-v5@example.test','历史预订确认','历史测试邮件',
        @history_time,'SIMULATED',1,@history_time,@history_time);
INSERT INTO mail_message (id,sender_id,recipient_id,sender_email,recipient_email,subject,body,
                          created_at,delivered_at,state,attempts,due_at)
VALUES (501,502,501,'legacy-staff@example.test','legacy-v5@example.test','历史中文站内信','V5迁移测试内容',
        @history_time,@history_time,'SIMULATED',1,@history_time);
COMMIT;

import java.sql.DriverManager;

class P5PerformanceFixture {
    public static void main(String[] args) throws Exception {
        String schema = System.getenv("P5_SCHEMA");
        String user = System.getenv("P5_DB_USER");
        String password = System.getenv("P5_DB_PASSWORD");
        boolean target = args[0].equals("seed-target");
        if (target) {
            if (!schema.equals("holiday_booking") || !user.equals("holiday_booking")) {
                throw new IllegalArgumentException("Unexpected deployment database settings");
            }
        } else if (!schema.matches("holiday_booking_perf_[a-f0-9]{8}") || !user.matches("p5_[a-f0-9]{8}")
                || !password.matches("[a-f0-9]{48}")) {
            throw new IllegalArgumentException("Invalid isolated fixture settings");
        }
        String port = target ? "23307" : "13307";
        String host = "jdbc:mysql://127.0.0.1:" + port + "/";
        String options = "?connectTimeout=4000&socketTimeout=20000&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        if (args[0].equals("prepare")) {
            try (var db = DriverManager.getConnection(host + "holiday_booking" + options, "root", System.getenv("P5_ROOT_PASSWORD"));
                    var sql = db.createStatement()) {
                sql.executeUpdate("create database " + schema + " character set utf8mb4 collate utf8mb4_0900_ai_ci");
                sql.executeUpdate("create user '" + user + "'@'%' identified by '" + password + "'");
                sql.executeUpdate("grant all privileges on " + schema + ".* to '" + user + "'@'%'");
            }
            System.out.println("Dedicated performance schema and login created.");
            return;
        }
        try (var db = DriverManager.getConnection(host + schema + options, user, password)) {
            db.setAutoCommit(false);
            try (var sql = db.createStatement()) {
                if (target) {
                    try (var counts = sql.executeQuery("""
                            select (select count(*) from user_account), (select count(*) from room_type),
                                   (select count(*) from room), (select count(*) from booking)
                            """)) {
                        counts.next();
                        for (int column = 1; column <= 4; column++) {
                            if (counts.getInt(column) != 0) {
                                throw new IllegalStateException("Target fixture requires a fresh disposable database");
                            }
                        }
                    }
                }
                sql.executeUpdate("create temporary table p5_sequence(id int primary key)");
                sql.executeUpdate("""
                    insert into p5_sequence
                    with recursive member(n) as (select 1 union all select n+1 from member where n<100)
                    select (a.n-1)*100+b.n from member a cross join member b
                    """);
                try (var account = db.prepareStatement("""
                    insert into user_account(id,created_at,updated_at,email,password_hash,display_name,role,enabled)
                    select id,utc_timestamp(6),utc_timestamp(6),concat('p5-load-',id,'@example.test'),?,concat('P5 ',id),'CUSTOMER',true
                    from p5_sequence where id<=50
                    """)) {
                    account.setString(1, System.getenv("P5_SYNTHETIC_PASSWORD_HASH"));
                    account.executeUpdate();
                }
                sql.executeUpdate("""
                    insert into room_type(id,created_at,updated_at,name,description,capacity,base_price,active)
                    select id,utc_timestamp(6),utc_timestamp(6),concat('P5 Type ',id),'Synthetic performance fixture',2,320.00,true
                    from p5_sequence where id<=10
                    """);
                sql.executeUpdate("""
                    insert into room(id,created_at,updated_at,room_type_id,number,active)
                    select id,utc_timestamp(6),utc_timestamp(6),floor((id-1)/10)+1,concat('P5-',id),true
                    from p5_sequence where id<=100
                    """);
                sql.executeUpdate("""
                    insert into booking_quote(id,created_at,updated_at,user_id,snapshot,expires_at,consumed_at)
                    select id,utc_timestamp(6),utc_timestamp(6),mod(id-1,50)+1,'{}',utc_timestamp(6),utc_timestamp(6)
                    from p5_sequence
                    """);
                sql.executeUpdate("""
                    insert into booking(id,created_at,updated_at,user_id,quote_id,check_in,check_out,total_amount,contact_name,contact_email,contact_phone,status,expires_at,confirmed_at)
                    select id,utc_timestamp(6),utc_timestamp(6),mod(id-1,50)+1,id,
                      if(id<=50,date_add(utc_date(),interval 14 day),date_sub(utc_date(),interval (floor((id-1)/100)+2) day)),
                      if(id<=50,date_add(utc_date(),interval 15 day),date_sub(utc_date(),interval (floor((id-1)/100)+1) day)),
                      320.00,'P5 guest','p5-load@example.test','13800000000','CONFIRMED',utc_timestamp(6),utc_timestamp(6)
                    from p5_sequence
                    """);
                sql.executeUpdate("""
                    insert into booking_revision(id,booking_id,revision_number,discount_ratio,total_amount,created_at)
                    select id,id,1,1.0000,320.00,utc_timestamp(6) from p5_sequence
                    """);
                sql.executeUpdate("""
                    insert into booking_room(id,revision_id,room_id,room_number,room_type_id,room_type_name,guests,total_amount)
                    select s.id,s.id,r.id,r.number,r.room_type_id,t.name,2,320.00
                    from p5_sequence s join room r on r.id=mod(s.id-1,100)+1 join room_type t on t.id=r.room_type_id
                    """);
                sql.executeUpdate("""
                    insert into booking_nightly_price(booking_room_id,stay_date,base_price,payable_price)
                    select id,check_in,320.00,320.00 from booking
                    """);
                sql.executeUpdate("""
                    insert into room_night(room_id,stay_date,state,booking_id)
                    select r.room_id,b.check_in,'BOOKED',b.id from booking b join booking_room r on r.id=b.id
                    """);
                try (var counts = sql.executeQuery("""
                    select (select count(*) from room), (select count(*) from booking),
                           (select count(*) from user_account where role='CUSTOMER')
                    """)) {
                    counts.next();
                    if (counts.getInt(1)!=100 || counts.getInt(2)!=10000 || counts.getInt(3)!=50) {
                        throw new IllegalStateException("Dataset size mismatch");
                    }
                }
            }
            db.commit();
            System.out.println("Dataset verified: 100 rooms, 10000 bookings, 50 customer accounts.");
        }
    }
}

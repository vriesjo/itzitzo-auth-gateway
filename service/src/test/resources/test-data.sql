INSERT INTO users (username, email, password, verified)
VALUES ('john_doe',
        'john_doe@company.io',
        '$2a$10$iPZ30cihGXhEvnxxP0SGN.N31ps3Iv7J/ZACcY.xXtNrSTSxp2iNm',
        FALSE) ON CONFLICT (username) DO NOTHING;;

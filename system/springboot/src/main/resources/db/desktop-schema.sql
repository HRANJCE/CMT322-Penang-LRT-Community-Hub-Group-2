CREATE TABLE IF NOT EXISTS admin (
 id INT AUTO_INCREMENT PRIMARY KEY,
 username VARCHAR(255) UNIQUE,
 password VARCHAR(255),
 name VARCHAR(255),
 avatar VARCHAR(255),
 role VARCHAR(30),
 phone VARCHAR(255),
 email VARCHAR(255)
);
CREATE TABLE IF NOT EXISTS community_user (
 id INT AUTO_INCREMENT PRIMARY KEY,
 username VARCHAR(50) NOT NULL UNIQUE,
 password VARCHAR(100) NOT NULL,
 name VARCHAR(80) NOT NULL,
 stakeholder_type VARCHAR(24) NOT NULL DEFAULT 'RESIDENT',
 role VARCHAR(16) NOT NULL DEFAULT 'USER',
 email VARCHAR(120),
 phone VARCHAR(32),
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS construction_update (
 id INT AUTO_INCREMENT PRIMARY KEY,
 title VARCHAR(180) NOT NULL,
 zone VARCHAR(120) NOT NULL,
 road_name VARCHAR(160) NOT NULL,
 impact_type VARCHAR(30) NOT NULL,
 start_time TIMESTAMP NOT NULL,
 end_time TIMESTAMP NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'PLANNED',
 details CLOB NOT NULL,
 alternate_route CLOB,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS community_feedback (
 id INT AUTO_INCREMENT PRIMARY KEY,
 user_id INT NOT NULL,
 construction_id INT,
 title VARCHAR(160) NOT NULL,
 category VARCHAR(40) NOT NULL,
 location VARCHAR(180) NOT NULL,
 description CLOB NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'SUBMITTED',
 staff_reply CLOB,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT fk_desktop_feedback_user FOREIGN KEY (user_id) REFERENCES community_user(id),
 CONSTRAINT fk_desktop_feedback_construction FOREIGN KEY (construction_id) REFERENCES construction_update(id) ON DELETE SET NULL
);
CREATE TABLE IF NOT EXISTS feedback_history (
 id INT AUTO_INCREMENT PRIMARY KEY,
 feedback_id INT NOT NULL,
 old_status VARCHAR(24),
 new_status VARCHAR(24) NOT NULL,
 note CLOB,
 operator_role VARCHAR(16) NOT NULL,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT fk_desktop_history_feedback FOREIGN KEY (feedback_id) REFERENCES community_feedback(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS feedback_locale (
 feedback_id INT PRIMARY KEY,
 author_locale VARCHAR(2) NOT NULL DEFAULT 'en',
 reply_locale VARCHAR(2),
 CONSTRAINT fk_desktop_feedback_locale FOREIGN KEY (feedback_id) REFERENCES community_feedback(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS feedback_history_locale (
 history_id INT PRIMARY KEY,
 note_locale VARCHAR(2) NOT NULL DEFAULT 'en',
 CONSTRAINT fk_desktop_history_locale FOREIGN KEY (history_id) REFERENCES feedback_history(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS feedback_map_pin (
 feedback_id INT PRIMARY KEY,
 latitude DECIMAL(10,7) NOT NULL,
 longitude DECIMAL(10,7) NOT NULL,
 show_on_map TINYINT NOT NULL DEFAULT 0,
 CONSTRAINT fk_desktop_pin_feedback FOREIGN KEY (feedback_id) REFERENCES community_feedback(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS localized_content (
 resource_type VARCHAR(32) NOT NULL,
 resource_id INT NOT NULL,
 locale VARCHAR(2) NOT NULL,
 field_name VARCHAR(40) NOT NULL,
 value_text CLOB NOT NULL,
 PRIMARY KEY (resource_type,resource_id,locale,field_name)
);
CREATE TABLE IF NOT EXISTS notice (
 id INT AUTO_INCREMENT PRIMARY KEY,
 title VARCHAR(255),
 content CLOB,
 time VARCHAR(255)
);
CREATE INDEX IF NOT EXISTS idx_desktop_feedback_status ON community_feedback(status);
CREATE INDEX IF NOT EXISTS idx_desktop_feedback_user ON community_feedback(user_id);
CREATE INDEX IF NOT EXISTS idx_desktop_feedback_date ON community_feedback(created_at);

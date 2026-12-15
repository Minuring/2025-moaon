CREATE TABLE tech_stack_registration (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tech_stack_id BIGINT NOT NULL,
    tech_stack_name VARCHAR(255) NOT NULL,
    raw_name VARCHAR(255) NOT NULL,
    article_draft_id BIGINT NOT NULL,
    article_draft_url VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

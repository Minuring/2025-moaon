ALTER TABLE tech_stack_registration
    DROP COLUMN article_draft_id,
    RENAME COLUMN article_draft_url TO article_url;

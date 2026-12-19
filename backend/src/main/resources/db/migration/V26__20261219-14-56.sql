ALTER TABLE tech_stack_registration
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN merged_into VARCHAR(255) NULL;

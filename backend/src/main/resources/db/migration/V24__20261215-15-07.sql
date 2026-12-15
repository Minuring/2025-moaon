CREATE TABLE tech_stack_alias (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alias_key VARCHAR(255) NOT NULL,
    target_key VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT UK_tech_stack_alias_alias_key UNIQUE (alias_key)
) ENGINE = InnoDB;

INSERT INTO tech_stack_alias (alias_key, target_key) VALUES
    ('githubactions', 'githubaction'),
    ('reactquery', 'tanstackquery'),
    ('c++', 'cpp'),
    ('awsec2', 'ec2'),
    ('amazonec2', 'ec2'),
    ('awss3', 's3'),
    ('amazons3', 's3'),
    ('awscloudwatch', 'cloudwatch'),
    ('awscloudfront', 'cloudfront'),
    ('junit', 'junit5'),
    ('okhttp', 'okhttp3'),
    ('tailwindcss', 'tailwind'),
    ('vue', 'vuejs'),
    ('nuxt', 'nuxtjs'),
    ('node', 'nodejs'),
    ('postgres', 'postgresql'),
    ('k8s', 'kubernetes'),
    ('golang', 'go'),
    ('springframework', 'spring'),
    ('jetpackcompose', 'compose'),
    ('kotlincoroutines', 'coroutines');

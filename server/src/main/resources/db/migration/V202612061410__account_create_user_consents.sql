-- What each user agreed to at sign-up (document versions) and when. Deleted with the account.
CREATE TABLE user_consents (
    user_id          BIGINT      PRIMARY KEY,
    terms_version    VARCHAR(20) NOT NULL,
    privacy_version  VARCHAR(20) NOT NULL,
    age_confirmed    BOOLEAN     NOT NULL,
    agreed_at        TIMESTAMP   NOT NULL,
    CONSTRAINT fk_user_consents_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

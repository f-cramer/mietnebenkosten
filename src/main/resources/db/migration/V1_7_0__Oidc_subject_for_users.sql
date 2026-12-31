-- "sub" claim of the linked Keycloak account, set by the first login. To link another account, set it to null.
ALTER TABLE "users"
    ADD COLUMN "oidc_subject" character varying(255),
    ADD CONSTRAINT "uk_users_oidc_subject" UNIQUE ("oidc_subject");

-- the first login finds the user by name ignoring case, which has to be unambiguous
CREATE UNIQUE INDEX "uk_users_username_lower" ON "users" (lower("username"));

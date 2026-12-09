-- E-mail is case-insensitive at the application level (lookups use lower(email)).
-- Enforce it in the database too, so two concurrent registrations of "A@x.com" / "a@x.com"
-- cannot both succeed. NOTE: fails if existing rows already differ only by case; merge or
-- rename those accounts first.
CREATE UNIQUE INDEX IF NOT EXISTS uk_users_email_lower ON users (lower(email));

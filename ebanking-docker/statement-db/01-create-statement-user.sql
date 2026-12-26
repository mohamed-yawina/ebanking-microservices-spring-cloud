-- Executed once during initialization of an empty PostgreSQL volume.

\getenv statement_user STATEMENT_DB_USERNAME
\getenv statement_password STATEMENT_DB_PASSWORD
\getenv statement_db POSTGRES_DB

CREATE ROLE :"statement_user" LOGIN PASSWORD :'statement_password'
    NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;

ALTER DATABASE :"statement_db" OWNER TO :"statement_user";

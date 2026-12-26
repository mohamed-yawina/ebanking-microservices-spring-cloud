-- Executed once by the PostgreSQL image, during initialization of an empty volume.
-- psql safely quotes the identifiers and passwords obtained from the container environment.
\getenv credit_user CREDIT_DB_USERNAME
\getenv credit_password CREDIT_DB_PASSWORD
\getenv credit_db POSTGRES_DB

CREATE ROLE :"credit_user" LOGIN PASSWORD :'credit_password'
    NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION;
ALTER DATABASE :"credit_db" OWNER TO :"credit_user";

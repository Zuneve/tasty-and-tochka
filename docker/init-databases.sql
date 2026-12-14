\getenv catalog_password CATALOG_DB_PASSWORD
\getenv ordering_password ORDERING_DB_PASSWORD

CREATE ROLE catalog LOGIN PASSWORD :'catalog_password';
CREATE ROLE ordering LOGIN PASSWORD :'ordering_password';
CREATE DATABASE catalog OWNER catalog;
CREATE DATABASE ordering OWNER ordering;
REVOKE CONNECT ON DATABASE catalog FROM PUBLIC;
REVOKE CONNECT ON DATABASE ordering FROM PUBLIC;

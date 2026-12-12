-- Run once as a local cluster administrator with psql.
\set ON_ERROR_STOP on
CREATE ROLE devintel_app LOGIN;
\password devintel_app
CREATE ROLE asset_reader LOGIN;
\password asset_reader
ALTER ROLE asset_reader SET default_transaction_read_only = on;
CREATE DATABASE devintel OWNER devintel_app;
CREATE DATABASE assets;
\connect assets
\ir assets.sql

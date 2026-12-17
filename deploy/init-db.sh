#!/bin/sh
set -eu
psql -v ON_ERROR_STOP=1 -U postgres -d postgres <<'SQL'
\getenv pass FITNESS_PASSWORD
CREATE ROLE fitness LOGIN PASSWORD :'pass';
CREATE DATABASE fitness_db OWNER fitness;
SQL

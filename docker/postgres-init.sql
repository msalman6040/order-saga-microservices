-- One PostgreSQL server, one database per service: services never read each other's tables.
CREATE DATABASE orders;
CREATE DATABASE payments;
CREATE DATABASE inventory;

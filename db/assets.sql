BEGIN;
CREATE SCHEMA inventory;
SET LOCAL search_path = inventory;
CREATE TABLE customer_master (
    customer_id bigint PRIMARY KEY,
    customer_name text NOT NULL,
    region text NOT NULL
);
CREATE TABLE product_master (
    product_id bigint PRIMARY KEY,
    product_name text UNIQUE NOT NULL,
    monthly_price numeric(10,2) NOT NULL CHECK (monthly_price >= 0)
);
CREATE TABLE order_master (
    order_id bigint PRIMARY KEY,
    customer_id bigint NOT NULL REFERENCES customer_master,
    ordered_on date NOT NULL,
    status text NOT NULL
);
CREATE TABLE order_details (
    detail_id bigint PRIMARY KEY,
    order_id bigint NOT NULL REFERENCES order_master,
    product_id bigint NOT NULL REFERENCES product_master,
    quantity integer NOT NULL CHECK (quantity > 0)
);
CREATE TABLE rm_asset_master (
    asset_id bigint PRIMARY KEY,
    detail_id bigint NOT NULL REFERENCES order_details,
    asset_name text NOT NULL,
    status text NOT NULL,
    created_on date NOT NULL
);
CREATE TABLE rm_tech_instance (
    instance_id bigint PRIMARY KEY,
    asset_id bigint NOT NULL REFERENCES rm_asset_master,
    location text NOT NULL,
    external_id text NOT NULL
);
CREATE TABLE rm_asset_relationship (
    parent_id bigint REFERENCES rm_asset_master,
    child_id bigint REFERENCES rm_asset_master,
    relation_type text NOT NULL,
    PRIMARY KEY (parent_id, child_id),
    CHECK (parent_id <> child_id)
);
CREATE INDEX orders_customer ON order_master(customer_id, ordered_on);
CREATE INDEX details_order ON order_details(order_id);
CREATE INDEX details_product ON order_details(product_id);
CREATE INDEX asset_detail ON rm_asset_master(detail_id);
CREATE INDEX instance_asset ON rm_tech_instance(asset_id);
CREATE INDEX relationship_child ON rm_asset_relationship(child_id);
INSERT INTO customer_master SELECT n, 'Sandbox ' || n, (ARRAY['East','West','North'])[1+n%3]
FROM generate_series(1,20) n;
INSERT INTO product_master VALUES (1,'Compute',950),(2,'Block storage',350),(3,'Managed database',2100);
INSERT INTO order_master SELECT n,1+n%20,DATE '2026-01-01'+n,'FULFILLED' FROM generate_series(1,150) n;
INSERT INTO order_details SELECT n, (n+1)/2, 1+n%3,1 FROM generate_series(1,300) n;
INSERT INTO rm_asset_master SELECT 100000+n,n,'node-'||n,
    CASE WHEN n%4=0 THEN 'RETIRED' ELSE 'ACTIVE' END, ordered_on+1
FROM generate_series(1,300) n JOIN order_master ON order_id=(n+1)/2;
INSERT INTO rm_tech_instance SELECT n,100000+n,'zone-'||(1+n%3),'ext-'||(n%250)
FROM generate_series(1,300) n WHERE n%4<>0;
INSERT INTO rm_asset_relationship SELECT 100000+n,100001+n,'DEPENDS_ON' FROM generate_series(1,299,2) n;
CREATE VIEW active_assets AS SELECT * FROM rm_asset_master WHERE status='ACTIVE';
GRANT USAGE ON SCHEMA inventory TO asset_reader;
GRANT SELECT ON ALL TABLES IN SCHEMA inventory TO asset_reader;
COMMIT;

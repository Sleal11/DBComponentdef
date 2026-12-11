-- Datos iniciales de la plataforma de subastas.
-- Se ejecuta una sola vez, cuando la tabla categories está vacía (ver InicializadorBD).
-- No modifica el modelo: el modelo completo está en subastas_tiempo_real.sql.

-- Categorías principales
INSERT INTO categories (name) VALUES
    ('Electrónica'),
    ('Hogar'),
    ('Moda'),
    ('Coleccionables'),
    ('Deportes'),
    ('Vehículos');

-- Subcategorías (parent_id apunta a la categoría principal)
INSERT INTO categories (name, parent_id) SELECT 'Celulares',     id FROM categories WHERE name = 'Electrónica';
INSERT INTO categories (name, parent_id) SELECT 'Computadoras',  id FROM categories WHERE name = 'Electrónica';
INSERT INTO categories (name, parent_id) SELECT 'Videojuegos',   id FROM categories WHERE name = 'Electrónica';
INSERT INTO categories (name, parent_id) SELECT 'Muebles',       id FROM categories WHERE name = 'Hogar';
INSERT INTO categories (name, parent_id) SELECT 'Cocina',        id FROM categories WHERE name = 'Hogar';
INSERT INTO categories (name, parent_id) SELECT 'Ropa',          id FROM categories WHERE name = 'Moda';
INSERT INTO categories (name, parent_id) SELECT 'Relojes',       id FROM categories WHERE name = 'Moda';
INSERT INTO categories (name, parent_id) SELECT 'Monedas',       id FROM categories WHERE name = 'Coleccionables';
INSERT INTO categories (name, parent_id) SELECT 'Arte',          id FROM categories WHERE name = 'Coleccionables';
INSERT INTO categories (name, parent_id) SELECT 'Bicicletas',    id FROM categories WHERE name = 'Deportes';
INSERT INTO categories (name, parent_id) SELECT 'Repuestos',     id FROM categories WHERE name = 'Vehículos';

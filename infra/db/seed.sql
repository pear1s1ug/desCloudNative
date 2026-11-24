-- =====================================================================
--  Datos de ejemplo - Nexus Gaming (desarrollo local)
--  Se cargan después de schema.sql. Precios en CLP.
-- =====================================================================

INSERT INTO categorias (nombre, descripcion) VALUES
  ('Periféricos',   'Mouse, audífonos, mousepads y webcams'),
  ('Teclados',      'Teclados mecánicos y de membrana'),
  ('Pantallas',     'Monitores gamer'),
  ('Muebles Gamer', 'Sillas y escritorios'),
  ('Componentes',   'Tarjetas gráficas y almacenamiento');

INSERT INTO productos (nombre, descripcion, precio, stock, imagen_url, categoria_id) VALUES
  ('Teclado mecánico 60% Hotswap',  'Switches lineales, RGB por tecla',          89990, 25, NULL, (SELECT id FROM categorias WHERE nombre = 'Teclados')),
  ('Mouse inalámbrico 26K DPI',      '58 g, batería 70 h',                        49990, 40, NULL, (SELECT id FROM categorias WHERE nombre = 'Periféricos')),
  ('Audífonos 7.1 inalámbricos',     'Micrófono desmontable, 2,4 GHz',            79990, 18, NULL, (SELECT id FROM categorias WHERE nombre = 'Periféricos')),
  ('Monitor 27" QHD 165 Hz',         'Panel IPS, 1 ms',                           289990, 12, NULL, (SELECT id FROM categorias WHERE nombre = 'Pantallas')),
  ('Monitor 34" Ultrawide 144 Hz',   'Curvo 1500R, HDR400',                       449990,  6, NULL, (SELECT id FROM categorias WHERE nombre = 'Pantallas')),
  ('Silla gamer ergonómica',         'Soporte lumbar, reclinable 155°',           199990,  8, NULL, (SELECT id FROM categorias WHERE nombre = 'Muebles Gamer')),
  ('Escritorio gamer 140 cm',        'Superficie de fibra de carbono',            159990,  7, NULL, (SELECT id FROM categorias WHERE nombre = 'Muebles Gamer')),
  ('Tarjeta gráfica RTX 5070 12 GB', 'GDDR7, DLSS 4',                             699990,  4, NULL, (SELECT id FROM categorias WHERE nombre = 'Componentes')),
  ('Mousepad XL RGB',                '90 x 40 cm, base antideslizante',            19990, 60, NULL, (SELECT id FROM categorias WHERE nombre = 'Periféricos')),
  ('Webcam Full HD 60 fps',          'Autofoco, micrófono estéreo',                39990,  3, NULL, (SELECT id FROM categorias WHERE nombre = 'Periféricos'));

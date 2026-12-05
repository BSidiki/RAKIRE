-- Principales villes du Burkina Faso : les chefs-lieux des treize régions historiques.
--
-- Sans elles, la table est vide : personne ne peut choisir sa ville dans ses réglages, et
-- tout ce qui en dépend reste sans effet — classement par ville, bonus « même ville » du
-- fil « Pour toi », liste des événements d'une ville.
--
-- Données géographiques neutres, à la différence du catalogue des alliances (R31) : une
-- ville dit où l'on vit, pas de qui l'on est. La liste s'étendra par de nouvelles
-- migrations (ou un écran d'administration), jamais en modifiant celle-ci.
--
-- ON CONFLICT : une base où ces villes ont déjà été saisies à la main ne doit pas faire
-- échouer la migration.
INSERT INTO cities (name, country_code) VALUES
    ('Ouagadougou', 'BF'),
    ('Bobo-Dioulasso', 'BF'),
    ('Koudougou', 'BF'),
    ('Ouahigouya', 'BF'),
    ('Kaya', 'BF'),
    ('Banfora', 'BF'),
    ('Fada N''Gourma', 'BF'),
    ('Tenkodogo', 'BF'),
    ('Dédougou', 'BF'),
    ('Dori', 'BF'),
    ('Gaoua', 'BF'),
    ('Manga', 'BF'),
    ('Ziniaré', 'BF')
ON CONFLICT (name, country_code) DO NOTHING;

-- Catalogue de départ : lots de pièces et cadeaux.
--
-- Décisions produit (septembre 2026) :
--   * 1 pièce = 1 F CFA. Les deux plus gros lots donnent 5 % et 10 % de pièces en plus :
--     chaque transaction Mobile Money coûte des frais, mieux vaut un achat que plusieurs.
--   * Le créateur reçoit 60 % du prix d'un cadeau (creator_xof), arrondi à l'inférieur.
--     Les 40 % restants couvrent frais des opérateurs, hébergement et marge.
--
-- Les prix se modifient ensuite en base, jamais en réécrivant cette migration. Un lot ou
-- un cadeau se retire en le désactivant (active = false), jamais en le supprimant : les
-- paiements et les envois passés y font référence.
--
-- Rien n'est inséré si le catalogue existe déjà : une base où il a été saisi à la main
-- n'est pas doublée.

INSERT INTO coin_packages (coins, price_xof)
SELECT coins, price_xof
FROM (VALUES (200, 200), (500, 500), (1000, 1000), (2625, 2500), (5500, 5000))
         AS lots(coins, price_xof)
WHERE NOT EXISTS (SELECT 1 FROM coin_packages);

-- Cadeaux au thème local, sans rien d'ethnique ni d'alcoolisé : le public est jeune.
-- icon_key désigne l'icône ; l'application embarque les siennes, par ce nom, pour ne rien
-- télécharger à l'ouverture du catalogue.
-- La catégorie RAKIRE rassemble les cadeaux « de réconciliation », offerts après un duel :
-- la noix de kola se partage pour se réconcilier.
INSERT INTO gifts (name, icon_key, category, coin_cost, creator_xof)
SELECT name, icon_key, category::gift_category, coin_cost, (coin_cost * 60) / 100
FROM (VALUES
          ('Cœur',             'gifts/coeur',       'STANDARD',   5),
          ('Bissap',           'gifts/bissap',      'STANDARD',  10),
          ('Zoom-koom',        'gifts/zoom-koom',   'STANDARD',  50),
          ('Riz gras',         'gifts/riz-gras',    'STANDARD', 100),
          ('Balafon',          'gifts/balafon',     'STANDARD', 250),
          ('Djembé',           'gifts/djembe',      'STANDARD', 500),
          ('Faso Dan Fani',    'gifts/faso-dan-fani','STANDARD', 1000),
          ('Étalon d''or',     'gifts/etalon',      'STANDARD', 5000),
          ('Noix de kola',     'gifts/kola',        'RAKIRE',    20),
          ('Main tendue',      'gifts/main-tendue', 'RAKIRE',   200)
     ) AS cadeaux(name, icon_key, category, coin_cost)
WHERE NOT EXISTS (SELECT 1 FROM gifts);

# Hybrid Generator

Mod NeoForge pour Minecraft 1.21.1. Le nom public est **Hybrid Generator**. L’identifiant historique `solar_chimney` sert aux sauvegardes, recettes, configs et intégrations. Conserver les identifiants existants ou prévoir une migration testée.

## Concevoir une machine

- Garder le style de la turbine solaire, de la turbine hydroélectrique et de la dynamo à saumure. Privilégier des formes contenues dans le bloc, des textures pixel art lisibles, des carters gris graphite, des touches de cuivre et des raccords identifiables. Utiliser la couleur de palier comme accent, même à l’arrêt.
- L’interface montre la production en FE/t, le palier, les entrées utiles et l’état qui demande une action. Palette commune avec un panneau d’inventaire gris, des cases en creux et des jauges lisibles. Réutiliser `GeneratorCardPanel` pour les cartes et leurs pages. Placer les explications dans le bouton « ? » et les détails dans les survols. Traduire les interfaces, objets et messages en français et en anglais.
- Chaque machine garde sa progression. Une membrane, un rotor ou un étage établit le palier et la production de base. Les cartes modifient ensuite les capacités. Les définitions de tiers et les tags d’ingrédients doivent être modifiables par les modpacks. Les recettes restent remplaçables par KubeJS ou par datapack.
- Utiliser les capacités NeoForge standard pour exposer les FE et les liquides. Vérifier les faces, le mode de simulation des capacités, la limite de transfert et la reprise après une entrée vide ou une sortie bouchée. Le serveur décide de la production, de la consommation et de la validité des emplacements. L’interface et Jade affichent l’état synchronisé.

| Machine | Paliers livrés | Définitions sous `data/solar_chimney/` |
|---|---|---|
| Turbine solaire | T1 à T4 | `solar_shaft_tiers/` |
| Turbine à eau | T1 à T3 | `hydro_tiers/` |
| Récupérateur de chaleur | T1 | `heat_recovery_tiers/` |

La dynamo à saumure, ses accessoires et le bac d’évaporation sont masqués dans les recettes et l’onglet créatif. Leurs identifiants, ressources et données restent disponibles pour charger les sauvegardes existantes.

## Cartes communes

- Réutiliser `solar_chimney:upgrade_card`, ses variantes et les réglages `[upgrades]`. La même pile de cartes de production fonctionne sur les quatre générateurs. Une carte ajoute le même pourcentage à la production de base de la machine. Avec les valeurs par défaut, dix cartes donnent +100 %.
- Réutiliser `GeneratorUpgrades` pour la validation, le plafond total, l’application des bonus et la persistance. Le palier minimal de la carte se compare au palier actuel de la machine. Afficher les cases des cartes activées qui ont un effet sur la machine. Autoriser la récupération d’une carte devenue inactive à la suite d’un changement de palier ou de config.
- La production est un effet commun. Les économies de combustible et le stockage FE s’appliquent aux machines qui disposent respectivement d’un combustible compatible et d’un tampon FE. Pour une carte qui combine plusieurs effets, chaque machine applique les effets pris en charge.
- Conserver les cartes posées en sauvegarde, à la recharge des réglages et à la casse du contrôleur. Vérifier aussi l’insertion par Maj-clic, le retrait et les limites cumulées avec plusieurs variantes.

## Vérifier les changements

- Exécuter `gradlew build runGameTestServer` avec Java 21. Pour une carte commune, vérifier son bonus sur plusieurs générateurs et la compatibilité avec une machine déjà placée.
- Pour une modification visuelle, ouvrir une seule instance de développement avec les mods de Spatial Ascension, le volume principal à 1 % et une copie de la sauvegarde. Contrôler la disposition, les survols, l’échelle de l’interface et le rendu en activité et à l’arrêt.

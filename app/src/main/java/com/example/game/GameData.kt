package com.example.game

data class ShopItemDef(
    val key: String,
    val title: String,
    val iconKey: String,
    val costs: List<Int>,
    val descriptions: List<String>,
    val weaponIndex: Int? = null
)

data class LevelDef(
    val index: Int,
    val title: String,
    val subtitle: String,
    val z: List<List<Int>>,
    val w: List<List<Int>>,
    val m: List<List<Int>>,
    val b: List<List<Int>>,
    val bossKey: String
)

data class EnemyArchetype(
    val code: Char,
    val baseCh: String,
    val maxHp: Float,
    val speed: Float,
    val radius: Float,
    val touchDamage: Float,
    val coinReward: Int
)

data class BossArchetype(
    val key: String,
    val displayName: String,
    val baseCh: String,
    val maxHp: Float,
    val speed: Float,
    val radius: Float,
    val touchDamage: Float,
    val coinReward: Int,
    val introSfx: String
)

object GameData {
    val hpMaxTiers = intArrayOf(1000, 1250, 1500, 2000)

    val weaponIconKeys = mapOf(
        1 to "GrBulletFireExtinguisher",
        2 to "GrIconGuitar",
        3 to "GrIconVinyl",
        4 to "GrIconBalloons",
        5 to "GrIconTeddy"
    )

    val crateSpriteKeys = mapOf(
        2 to "GrCrateGuitar",
        3 to "GrCrateVinyl",
        4 to "GrCrateBalloons",
        5 to "GrCrateTeddy"
    )

    val weaponShortNames = mapOf(
        1 to "Foam",
        2 to "Guitar",
        3 to "Vinyl",
        4 to "Bombs",
        5 to "Teddy"
    )

    val shopItems = listOf(
        ShopItemDef(
            key = "fe",
            title = "Fire Extinguisher",
            iconKey = "GrBulletFireExtinguisher",
            costs = listOf(100, 200, 500),
            descriptions = listOf("Your trusty default weapon", "More foam range", "Stronger foam burst"),
            weaponIndex = 1
        ),
        ShopItemDef(
            key = "gt",
            title = "Guitar",
            iconKey = "GrIconGuitar",
            costs = listOf(100, 300, 700),
            descriptions = listOf("Wield your axe and spin", "Longer jam time", "Power chords"),
            weaponIndex = 2
        ),
        ShopItemDef(
            key = "vi",
            title = "Vinyl",
            iconKey = "GrIconVinyl",
            costs = listOf(100, 450, 1000),
            descriptions = listOf("Old classics cut monsters down", "Double throw, 10 discs", "Triple throw, 15 discs"),
            weaponIndex = 3
        ),
        ShopItemDef(
            key = "wb",
            title = "Toxic Water Bombs",
            iconKey = "GrIconBalloons",
            costs = listOf(75, 300, 700),
            descriptions = listOf("Bang and the zombies are gone", "5 toxic bombs", "Bigger splash and range"),
            weaponIndex = 4
        ),
        ShopItemDef(
            key = "tb",
            title = "Exploding Teddy",
            iconKey = "GrIconTeddy",
            costs = listOf(100, 450, 1000),
            descriptions = listOf("Goes off with a big bang", "Bigger bang", "Nuclear power"),
            weaponIndex = 5
        ),
        ShopItemDef(
            key = "hp",
            title = "Health Pack",
            iconKey = "CoinCollectable",
            costs = listOf(100, 250, 600),
            descriptions = listOf("Increase your stamina", "1250 health", "1500 health (2000 at 3★)"),
            weaponIndex = null
        )
    )

    val levels = listOf(
        LevelDef(
            index = 0,
            title = "Stage 1",
            subtitle = "Werewolf Boss",
            z = listOf(listOf(2, 5, 10), listOf(10, 10, 30)),
            w = listOf(listOf(0, 0, 0), listOf(0, 0, 0)),
            m = listOf(listOf(0, 0, 0), listOf(0, 0, 0)),
            b = listOf(listOf(0, 0, 0), listOf(0, 1, 0)),
            bossKey = "wolf"
        ),
        LevelDef(
            index = 1,
            title = "Stage 2",
            subtitle = "Mummy Boss",
            z = listOf(listOf(10, 15), listOf(20, 10, 0), listOf(24, 0, 35)),
            w = listOf(listOf(5, 5), listOf(5, 8, 20), listOf(0, 20, 10)),
            m = listOf(listOf(0, 0), listOf(0, 0, 0), listOf(0, 0, 0)),
            b = listOf(listOf(0, 5), listOf(3, 4, 2), listOf(1, 0, 1)),
            bossKey = "mummy"
        ),
        LevelDef(
            index = 2,
            title = "Stage 3",
            subtitle = "Zombie Boss",
            z = listOf(listOf(30, 0), listOf(45, 30), listOf(30, 30, 30, 30)),
            w = listOf(listOf(0, 10), listOf(0, 10), listOf(0, 5, 5, 10)),
            m = listOf(listOf(0, 20), listOf(5, 10), listOf(5, 5, 5, 10)),
            b = listOf(listOf(5, 0), listOf(5, 2), listOf(5, 2, 0, 5)),
            bossKey = "zombie"
        ),
        LevelDef(
            index = 3,
            title = "Stage 4",
            subtitle = "Frankie Boss",
            z = listOf(listOf(50, 50), listOf(0, 0), listOf(0, 35, 45)),
            w = listOf(listOf(0, 0), listOf(20, 20), listOf(0, 5, 5)),
            m = listOf(listOf(0, 0), listOf(0, 0), listOf(25, 5, 10)),
            b = listOf(listOf(0, 3), listOf(5, 5), listOf(5, 0, 5)),
            bossKey = "frankie"
        ),
        LevelDef(
            index = 4,
            title = "Stage 5",
            subtitle = "Ghost Boss",
            z = listOf(listOf(35, 35), listOf(35, 35), listOf(50, 50, 50)),
            w = listOf(listOf(5, 5), listOf(10, 5), listOf(0, 0, 0)),
            m = listOf(listOf(5, 10), listOf(5, 10), listOf(0, 0, 0)),
            b = listOf(listOf(0, 5), listOf(2, 2), listOf(2, 2, 2)),
            bossKey = "ghost"
        )
    )

    val enemies = mapOf(
        'Z' to EnemyArchetype('Z', "ZOMBIE", 50f, 52f, 12f, 10f, 3),
        'M' to EnemyArchetype('M', "MUMMY", 200f, 70f, 12f, 11f, 5),
        'W' to EnemyArchetype('W', "WEREWOLF", 150f, 64f, 12f, 13f, 4),
        'B' to EnemyArchetype('B', "ZOMBIE_BIG", 500f, 48f, 20f, 25f, 8)
    )

    val bosses = mapOf(
        "wolf" to BossArchetype("wolf", "Werewolf", "WEREWOLF_BOSS", 9000f, 120f, 40f, 40f, 300, "SFX_Werewolf_Howl"),
        "mummy" to BossArchetype("mummy", "Mummy", "MUMMY_BOSS", 12000f, 100f, 42f, 100f, 400, "SFX_Mummy_Moan_1"),
        "zombie" to BossArchetype("zombie", "Zombie", "ZOMBIE_BOSS_WALK", 12000f, 55f, 36f, 50f, 500, "SFX_Zombie_Laugh_1"),
        "frankie" to BossArchetype("frankie", "Frankie", "BOSS_FRANKIE", 12000f, 0f, 50f, 300f, 600, "SFX_Frankie_Roar_1"),
        "ghost" to BossArchetype("ghost", "Ghost", "BOSS_GHOST_WALK", 6000f, 90f, 34f, 0f, 800, "SFX_Ghost_Laugh_1")
    )

    val survivalBossOrder = listOf("wolf", "mummy", "zombie", "frankie", "ghost")

    val ghostWaypoints = listOf(
        96f to 440f, 96f to 880f, 556f to 332f, 1148f to 332f, 860f to 664f,
        316f to 664f, 1328f to 584f, 1900f to 584f, 720f to 880f, 1320f to 880f,
        1980f to 1184f, 1980f to 780f, 2275f to 1264f, 2275f to 712f, 2579f to 644f,
        1982f to 664f, 1638f to 1284f, 436f to 1284f, 184f to 938f, 482f to 1120f
    )
}

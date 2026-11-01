execute unless data storage srn_showcase:state built run return 0
data modify storage srn_showcase:verification state set from storage srn_showcase:state
execute in minecraft:overworld run data modify storage srn_showcase:verification controller set from block 22 -55 22
execute in minecraft:overworld run data modify storage srn_showcase:verification drawer_stone set from block 20 -55 28
execute in minecraft:overworld run data modify storage srn_showcase:verification drawer_logs set from block 20 -55 30
execute in minecraft:overworld run data modify storage srn_showcase:verification import_source set from block 28 -55 27
execute in minecraft:overworld run data modify storage srn_showcase:verification blacklist_source set from block 52 -55 27
execute in minecraft:overworld run data modify storage srn_showcase:verification tag_export set from block 34 -55 27
execute in minecraft:overworld run data modify storage srn_showcase:verification fuzzy_export set from block 46 -55 27
execute in minecraft:overworld run data modify storage srn_showcase:verification interface set from block 40 -55 28
execute in minecraft:overworld run data modify storage srn_showcase:verification interface_output set from block 40 -56 27
execute in minecraft:overworld run data modify storage srn_showcase:verification crafter_1 set from block 24 -55 40
execute in minecraft:overworld run data modify storage srn_showcase:verification crafter_2 set from block 32 -55 40
execute in minecraft:overworld run data modify storage srn_showcase:verification iron_provider set from block 40 -55 40
execute in minecraft:overworld run data modify storage srn_showcase:verification glass_provider set from block 48 -55 40
execute in minecraft:overworld run data modify storage srn_showcase:verification patterns set from block 32 -55 44
execute in minecraft:overworld run data modify storage srn_showcase:verification wireless set from block 46 -55 22
execute in minecraft:overworld run data modify storage srn_showcase:verification dimensional set from block 52 -55 40
execute in minecraft:overworld run data modify storage srn_showcase:verification furnace_iron set from block 40 -55 39
execute in minecraft:overworld run data modify storage srn_showcase:verification furnace_glass set from block 48 -55 39
execute in minecraft:the_nether run data modify storage srn_showcase:verification nether_transceiver set from block 20 201 20
execute in minecraft:the_nether run data modify storage srn_showcase:verification nether_storage set from block 22 201 20
execute store result storage srn_showcase:verification game_time long 1 run time query gametime
tellraw @a [{"text":"[SRN] Проверка сохранена: srn_showcase:verification. FE="},{"nbt":"controller.Energy","storage":"srn_showcase:verification"},{"text":"; булыжник="},{"nbt":"drawer_stone.StoredCount","storage":"srn_showcase:verification"}]

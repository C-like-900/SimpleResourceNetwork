execute if data storage srn_showcase:state built run return 0
execute in minecraft:overworld unless loaded 16 -55 16 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 16 -55 16 run return 0
execute in minecraft:overworld unless loaded 16 -55 32 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 16 -55 32 run return 0
execute in minecraft:overworld unless loaded 16 -55 48 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 16 -55 48 run return 0
execute in minecraft:overworld unless loaded 32 -55 16 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 32 -55 16 run return 0
execute in minecraft:overworld unless loaded 32 -55 32 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 32 -55 32 run return 0
execute in minecraft:overworld unless loaded 32 -55 48 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 32 -55 48 run return 0
execute in minecraft:overworld unless loaded 48 -55 16 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 48 -55 16 run return 0
execute in minecraft:overworld unless loaded 48 -55 32 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 48 -55 32 run return 0
execute in minecraft:overworld unless loaded 48 -55 48 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:overworld unless loaded 48 -55 48 run return 0
execute in minecraft:the_nether unless loaded 20 201 20 run schedule function srn_showcase:bootstrap 2s replace
execute in minecraft:the_nether unless loaded 20 201 20 run return 0
scoreboard objectives add srn_showcase dummy
scoreboard players set #blocked srn_showcase 0
execute in minecraft:overworld run function srn_showcase:preflight_overworld
execute in minecraft:the_nether run function srn_showcase:preflight_nether
execute if score #blocked srn_showcase matches 1 run tellraw @a {"text":"[SRN] Площадка занята: демонстрация не построена, существующие блоки сохранены.","color":"red"}
execute if score #blocked srn_showcase matches 1 run return 0
execute in minecraft:overworld run function srn_showcase:build_overworld
execute in minecraft:the_nether run function srn_showcase:build_nether
data merge storage srn_showcase:state {built:1b,version:2,repaired_tag_fixture:1b,controller:[I;22,-55,22],dimension:"minecraft:overworld"}
schedule function srn_showcase:start_jobs 10s replace
schedule function srn_showcase:verify 30s replace
tellraw @a {"text":"[SRN] Демонстрация построена один раз. Книга и инструменты у входа. Автокрафт запустится через 10 секунд.","color":"aqua"}

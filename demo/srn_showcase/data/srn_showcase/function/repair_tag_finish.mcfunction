data modify storage srn_showcase:state repaired_tag_fixture set value 1b
data modify storage srn_showcase:tag_repair status set value "complete"
schedule function srn_showcase:verify 2s replace
tellraw @a {"text":"[SRN] Исправлен стенд TAG: рычаг выключен, фактические предметы возвращены в резерв сети. Любой общий тег может совпасть даже у брёвен и камня.","color":"green"}

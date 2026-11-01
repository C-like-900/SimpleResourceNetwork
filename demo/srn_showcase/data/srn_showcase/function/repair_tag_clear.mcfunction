execute if data storage srn_showcase:state repaired_tag_fixture run return 0
execute unless data storage srn_showcase:tag_repair copied run return 0
execute in minecraft:overworld unless data block 34 -55 27 Items[0] run function srn_showcase:repair_tag_finish
execute if data storage srn_showcase:state repaired_tag_fixture run return 0
execute in minecraft:overworld unless data block 24 -55 27 Items[0] run return 0
data modify storage srn_showcase:tag_repair comparison set from storage srn_showcase:tag_repair original_items
execute in minecraft:overworld store success score #tag_source_diff srn_showcase run data modify storage srn_showcase:tag_repair comparison set from block 34 -55 27 Items
execute if score #tag_source_diff srn_showcase matches 1 run return 0
data modify storage srn_showcase:tag_repair comparison set from storage srn_showcase:tag_repair original_items
execute in minecraft:overworld store success score #tag_target_diff srn_showcase run data modify storage srn_showcase:tag_repair comparison set from block 24 -55 27 Items
execute if score #tag_target_diff srn_showcase matches 1 run return 0
execute in minecraft:overworld store success score #tag_clear srn_showcase run data modify block 34 -55 27 Items set value []
execute if score #tag_clear srn_showcase matches 1 run function srn_showcase:repair_tag_finish

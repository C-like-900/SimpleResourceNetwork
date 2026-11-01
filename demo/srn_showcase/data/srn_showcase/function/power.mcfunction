# A refill uses block-entity NBT, so it is intentionally infrequent and limited to this controller.
execute in minecraft:overworld unless block 22 -55 22 simple_resource_network:controller run return 0
execute in minecraft:overworld store result score #energy srn_showcase run data get block 22 -55 22 Energy
execute if score #energy srn_showcase matches ..99999 in minecraft:overworld run data modify block 22 -55 22 Energy set value 1050000

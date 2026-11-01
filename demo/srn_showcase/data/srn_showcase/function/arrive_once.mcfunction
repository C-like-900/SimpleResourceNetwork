execute if data storage srn_showcase:state delivered run return 0
execute in minecraft:overworld positioned 18.5 -55 18.5 as @a[sort=nearest,limit=1] run function srn_showcase:visit
execute in minecraft:overworld positioned 18.5 -55 18.5 run tag @a[sort=nearest,limit=1] add srn_showcase_arrived
data modify storage srn_showcase:state delivered set value 1b

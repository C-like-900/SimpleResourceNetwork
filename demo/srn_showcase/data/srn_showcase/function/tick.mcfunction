execute unless data storage srn_showcase:state built run return 0
# Inspect FE once per second; refill only when below 100000, avoiding NBT reloads every tick.
scoreboard players add #clock srn_showcase 1
execute if score #clock srn_showcase matches 20.. run function srn_showcase:power
execute if score #clock srn_showcase matches 20.. run scoreboard players set #clock srn_showcase 0
execute unless data storage srn_showcase:state delivered if entity @a run function srn_showcase:arrive_once

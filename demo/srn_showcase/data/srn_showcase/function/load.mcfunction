# This load hook never rebuilds an existing showcase.
execute if data storage srn_showcase:state built unless data storage srn_showcase:state repaired_tag_fixture run schedule function srn_showcase:repair_tag_fixture 2s replace
execute if data storage srn_showcase:state built unless data storage srn_showcase:state jobs_started run schedule function srn_showcase:start_jobs 10s replace
execute if data storage srn_showcase:state built run return 0
execute in minecraft:overworld run forceload add 16 16 60 60
execute in minecraft:the_nether run forceload add 16 16 24 24
schedule function srn_showcase:bootstrap 2s replace

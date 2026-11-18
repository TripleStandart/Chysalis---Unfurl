p() { echo "=== $1 | $2"; javap -p -cp "$CP" "$1" 2>&1 | grep -E "$2" | head -60; }
p net.minecraft.world.level.block.Blocks 'WOOL|CARPET'
p net.minecraft.world.level.material.PushReaction '.'
p net.minecraft.world.level.block.state.BlockBehaviour\$Properties 'push|Push|destroy|Destroy|public'
p net.minecraft.world.level.storage.ValueInput '.'
p net.minecraft.world.level.storage.ValueOutput '.'
p net.minecraft.world.entity.player.Inventory 'add|place'
p net.minecraft.world.level.Level 'mayInteract'
p net.minecraft.world.entity.player.Player 'mayBuild|getInventory'

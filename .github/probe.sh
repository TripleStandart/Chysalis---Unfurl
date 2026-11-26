p() { echo "=== $1 | $2"; javap -p -cp "$CP" "$1" 2>&1 | grep -E "$2" | head -60; }
p net.minecraft.world.level.block.DoorBlock 'updateShape|neighborChanged|useWithoutItem|getStateForPlacement|setPlacedBy|playerWillDestroy|isPathfindable|playSound|setOpen'
p net.minecraft.world.level.block.state.properties.EnumProperty 'static'
p net.minecraft.world.level.block.state.properties.IntegerProperty 'static'
p net.minecraft.world.level.block.state.properties.BlockSetType 'public'
p net.minecraft.world.level.block.state.properties.BlockStateProperties 'HORIZONTAL_FACING|OPEN|POWERED'
p net.minecraft.world.item.context.BlockPlaceContext 'public'
p net.minecraft.world.level.redstone.Orientation 'public'
p net.minecraft.world.level.SignalGetter 'hasNeighborSignal'

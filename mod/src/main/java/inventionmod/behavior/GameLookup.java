package inventionmod.behavior;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import inventionmod.script.ScriptPosition;
import inventionmod.script.ScriptProblem;

/** Turns what scripts write into what Minecraft uses, and back. */
class GameLookup {
	static <T> Holder.Reference<T> find(Registry<T> registry, String kind, String idText) {
		Identifier id = parseId(idText);
		Optional<Holder.Reference<T>> found = registry.get(id);
		return found.orElseThrow(() -> new ScriptProblem("There is no " + kind + " called '" + idText + "'."));
	}

	static Identifier parseId(String idText) {
		Identifier id = Identifier.tryParse(idText);
		if (id == null) {
			throw new ScriptProblem("'" + idText + "' is not a Minecraft id.");
		}
		return id;
	}

	static ScriptPosition toScript(Vec3 position) {
		return new ScriptPosition(position.x, position.y, position.z);
	}

	static ScriptPosition toScript(BlockPos position) {
		return new ScriptPosition(position.getX(), position.getY(), position.getZ());
	}

	static Vec3 toVector(ScriptPosition position) {
		return new Vec3(position.x(), position.y(), position.z());
	}

	static BlockPos toBlock(ScriptPosition position) {
		return BlockPos.containing(position.x(), position.y(), position.z());
	}
}

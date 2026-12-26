package baritone.api;

import baritone.api.behavior.IPathingBehavior;
import baritone.api.pathing.calc.IPathingControlManager;
import baritone.api.process.ICustomGoalProcess;
import baritone.api.process.IElytraProcess;
import baritone.api.utils.IInputOverrideHandler;

public interface IBaritone {
	IPathingControlManager getPathingControlManager();

	ICustomGoalProcess getCustomGoalProcess();

	IPathingBehavior getPathingBehavior();

	IElytraProcess getElytraProcess();

	IInputOverrideHandler getInputOverrideHandler();
}

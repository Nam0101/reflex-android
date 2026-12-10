package androidshowcase.reflex.viewmodel

/**
 * What a piece of state with rules of its own answers to an action, when several screens nest it (a drawing canvas, a
 * pager, a form): it [Changed], it changed and asks for [Run]ning some work, or it [Ignored] the action. The piece stays
 * a plain value with a pure `reduce(action): Step<Piece, Work>`, so its rules are written and tested once; each screen
 * holds it in its `State`, maps its own actions to the piece's and turns the work into its own effects with [embed].
 */
sealed interface Step<out Child, out Work> {
  class Changed<out Child>(val state: Child) : Step<Child, Nothing>

  class Run<out Child, out Work>(val state: Child, val work: Work) : Step<Child, Work>

  data object Ignored : Step<Nothing, Nothing>
}

/**
 * Applies a nested piece's [step] to this screen state: [set] puts the piece's new state in, [run] turns its work into
 * the screen's effect. An [Step.Ignored] step leaves the state as it is with no effect, so the screen reports the action
 * as ignored, as a driver's `do` answers it.
 *
 * `is Action.Next -> state.embed(state.pager.reduce(PagerAction.Next), { copy(pager = it) }) { load(it.page) }`
 */
fun <State, Message, Child, Work> State.embed(
  step: Step<Child, Work>,
  set: State.(Child) -> State,
  run: (Work) -> Effect<Message>,
): Next<State, Message> = when (step) {
  is Step.Changed -> set(step.state).next()
  is Step.Run -> set(step.state).next(run(step.work))
  Step.Ignored -> next()
}

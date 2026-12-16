# Strength training

Fitty helps a lifter follow a training program and record their strength training.

## Language

**Training program**:
A plan that specifies what the lifter should do on each training day.
_Avoid_: Workout, routine

**Training week**:
One pass through a training program's training days, independent of calendar weeks. When a program alternates heavy and light weeks, each training week runs as either a heavy or light variant.

**Training day**:
A selectable plan in a training program that lists exercises in the order the lifter intends to do them. Each exercise may have a target for that day.
_Avoid_: Workout session

**Exercise catalog**:
The collection of built-in exercises and exercises the lifter creates for reuse across training days.

**Exercise type**:
The kind of result the lifter records for an exercise: weight and repetitions, repetitions, duration, or distance.

**Primary equipment**:
The single equipment category that helps define an exercise, such as the barbell in a barbell bench press. An unspecified category leaves equipment needs unknown. An equipment-free exercise explicitly requires no gear.

**Additional equipment**:
Gear used alongside the primary equipment. Each item can be required or optional for a particular exercise variant, such as a required bench or an optional lifting belt.

**Technical difficulty**:
How hard the exercise technique is to learn. The three levels are beginner, intermediate, and advanced.

**Primary muscle group**:
The muscle group an exercise mainly targets.

**Assisting muscle group**:
A muscle group that helps perform the movement while another group is the primary target.

**Recommended replacement**:
An exercise that closely matches the movement of the exercise the lifter wants to replace. _(Deferred beyond v2.)_

**Same-muscle alternative**:
An exercise that targets the same muscle group and can use a different movement or different equipment. _(Deferred beyond v2.)_

**Workout session**:
A single workout based on the training day the lifter chooses at the start.
_Avoid_: Training day, training program

**In-progress workout**:
A workout session the lifter has started and can still continue with its logged sets.

**Readiness check-in**:
An optional pre-workout prompt where the lifter can report feeling recovered or fatigued before starting a workout session.

**Lightened session**:
A workout session temporarily eased for the day through adjusted session targets, without changing the training program, training week variant, or future set suggestions.
_Avoid_: Light week, deload week

**Logged set**:
A record of what the lifter completed in one set, using the measures for that exercise type.
_Avoid_: Planned set, trial set

**Per-side set**:
One set in which the lifter performs the exercise separately on each side. Both sides share one target and one recorded result per side, based on the weaker side when results differ.

**Weight recording method**:
What the kilograms recorded for a weight-and-repetitions exercise represent. The lifter records total weight, weight per implement in a matching pair, added weight, machine load, or assistance.

**Body metric**:
A built-in or custom quantity the lifter tracks over time, such as body weight in kilograms or waist circumference in centimeters.

**Body measurement**:
A single recorded value of a body metric. For paired body parts, left, right, and unspecified measurements have separate histories.

**Body measurement entry**:
One or more body measurements that share a date and time.

**Tonnage**:
The sum of external weight in kilograms times repetitions across logged sets, counting both implements in a pair and each side's work once. Body weight and assistance do not contribute to tonnage.
_Also called_: External tonnage

**Estimated tonnage**:
The sum of estimated load times repetitions across logged sets. For exercises that move the full body weight, estimated load equals body weight at the time of the workout plus added weight minus assistance.

**Set suggestion**:
Values Fitty proposes for an upcoming set from an earlier logged set of the same exercise or from a weight calibration. The lifter can confirm or adjust them when recording the completed set.

**Weight calibration**:
An optional flow for finding an initial working weight for a weight-and-repetitions exercise with no history, either through trial sets or a repetition-maximum estimate.

**Trial set**:
A temporary set performed during weight calibration to test whether a weight fits the exercise. It is discarded unless the lifter accepts it as their first logged set.
_Avoid_: Warm-up set, logged set

**Session target**:
A temporary target adjusted for an exercise during a workout session without changing the training day plan.
_Avoid_: Plan, program target

**Exercise timer**:
A timer the lifter starts to measure how long they perform a set.

**Rest timer**:
A countdown between sets that starts manually or automatically after a set is logged.

**Workout history**:
The record of completed workout sessions and their logged sets, with exercise names preserved as they were during each session. Each session belongs to the date it ended in the lifter's current time zone.

**Personal record**:
A result that beats the lifter's best previous result for the same metric across all comparable workout history. The first result establishes the baseline.

**Estimated one-repetition maximum (e1RM)**:
An estimate of the heaviest weight the lifter could lift once for an exercise variant, based on the weight and repetitions in a logged set.

**Weekly streak**:
A run of consecutive Monday-to-Sunday weeks in which the lifter trains on at least a given number of distinct days each week. Fitty tracks separate streaks for one, two, and three days.

**Training anniversary**:
The date marking each full year since the lifter's first completed workout in workout history.

**Milestone**:
A cumulative training total the lifter reaches for the first time, such as 100 completed workout sessions.

**Fitty update**:
A newer Fitty release that can replace the installed app while preserving the lifter's training programs and workout records.

**Fitty Test**:
The separately installed edition of Fitty for trying prereleases alongside the stable app.

**Current consent**:
The lifter's confirmation of adult age, acceptance of the Terms of Use, acknowledgment of the Privacy Policy, and understanding that the recommendations described in the training safety guide are informational. The saved revisions must meet the required revision of each of the three documents.

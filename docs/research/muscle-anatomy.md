# Muscle groups, individual muscles and exercise emphasis

A useful distinction depends on the exercise. For example, standing and seated calf raises produced different growth in the gastrocnemius, while the soleus grew similarly in both conditions. A single label for calves hides that difference. Assigning each variation exclusively to one muscle would also misrepresent the result. [12-week calf-raise trial](https://pubmed.ncbi.nlm.nih.gov/38156065/)

## What the 14 labels describe

Fitty uses the same [14 catalog labels](../../app/src/main/java/com/delaynore/fitty/data/exercises/CatalogExercise.kt#L24-L39) for [primary and assisting muscle groups](../../GLOSSARY.md#language). The examples below interpret those labels using [FIPAT’s Terminologia Anatomica, second edition (TA2)](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf). The numbers identify anatomical entries. The examples do not define exclusive membership.

| Fitty label | Anatomical scope | Examples and TA2 entries |
| --- | --- | --- |
| `BACK` | Region | Latissimus dorsi, trapezius, rhomboid major and erector spinae [2226–2254](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=61) |
| `UPPER_TRAPS` | Part of one muscle | Descending (superior) part of trapezius [2226–2229](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=61) |
| `LOWER_BACK` | Subregion | Lumbar erector spinae includes iliocostalis lumborum [2254–2258](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=62) |
| `SHOULDERS` | Region | Deltoid and rotator cuff muscles. The deltoid has clavicular, acromial and scapular spinal parts [2452–2456](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=69) |
| `CHEST` | Region | Pectoralis major and minor are distinct muscles. The clavicular and sternocostal heads belong to pectoralis major [2301–2305](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=63) |
| `BICEPS`, `TRICEPS` | Individual arm muscles | Biceps brachii and triceps brachii, each with named heads [2464–2474](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=70) |
| `FOREARMS` | Region | Flexor and extensor compartments [2476, 2494](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=70) |
| `ABS` | Abdominal muscles | Rectus abdominis and external oblique [2357, 2364](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) |
| `GLUTES` | Muscle group | Gluteus maximus, medius and minimus [2598–2600](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) |
| `QUADRICEPS` | Muscle complex | Rectus femoris and the lateral, intermediate and medial vasti [2613–2620](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) |
| `HAMSTRINGS` | Posterior thigh group | Semitendinosus, semimembranosus and the long head of biceps femoris [2638–2642](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) |
| `HIP_FLEXORS` | Shared action | Iliopsoas and rectus femoris [2593, 2614](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) · [Hip flexion analysis](https://pubmed.ncbi.nlm.nih.gov/39021428/) |
| `CALVES` | Region | Gastrocnemius and soleus [2657–2660](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) |

## Which distinctions change the comparison?

- **Back.** During isometric holds, seated rows produced the highest combined middle trapezius and rhomboid signal. Both seated rows and wide-grip pulldowns ranked highest for the ratio of latissimus dorsi to biceps activity. The combined signal cannot distinguish individual rhomboids from middle trapezius. A separate study found substantial upper and lower back activity during bent-over rows. [Pulldown and row study](https://pubmed.ncbi.nlm.nih.gov/15228624/) · [Three rowing variations](https://pubmed.ncbi.nlm.nih.gov/19197209/)
- **Deltoid.** In 12 trained men, the reverse pec deck produced greater posterior deltoid activity than seated rows or inclined pulldowns. The anterior portion showed no significant difference. This supports describing a posterior emphasis for that comparison. Surface electromyography (EMG) measured electrical activity during the exercises. The study did not track growth or estimate fractions of a logged set. [Deltoid EMG study](https://pubmed.ncbi.nlm.nih.gov/24947920/)
- **Chest.** After eight weeks in untrained men, incline presses produced greater increases in pectoralis major thickness than flat or combined training at only one of three sites, the second intercostal space. Isometric strength gains did not differ significantly. A measurement site does not establish an isolated head or a three-way upper, middle and lower split. [Bench press trial](https://pubmed.ncbi.nlm.nih.gov/32922646/)
- **Legs.** In 17 men, ten weeks of full or half squats increased knee extensor volume without significant changes in rectus femoris or hamstring volume. Full squats produced larger gains in gluteus maximus and adductor volume. A broad quadriceps label cannot predict each component’s response, and the 14 labels have no dedicated adductor entry. [Squat depth trial](https://pubmed.ncbi.nlm.nih.gov/31230110/) · [Catalog labels](../../app/src/main/java/com/delaynore/fitty/data/exercises/CatalogExercise.kt#L24-L39)

## Where totals overlap

A [barbell row](../../app/src/main/java/com/delaynore/fitty/data/exercises/BuiltInExercises.kt#L94-L95) has `BACK` as primary and `LOWER_BACK` as assisting. If a back summary includes both roles, three logged sets match both labels but still represent three sets. The same overlap arises if a summary includes both trapezius and its upper part. A broad back label alone gives no basis for assigning every set to each muscle underneath it. [Catalog roles](../redesign/exercise-catalog.md) · [TA2 back muscles](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf#page=61)

A second overlap crosses categories. Rectus femoris belongs to the quadriceps and contributes to hip flexion. Mapping it to both labels would duplicate the same muscle in a combined total. The anatomical study estimated torque from cadaver measurements at different joint angles. It provides no fixed share of a lifter’s [tonnage](../../GLOSSARY.md#language) for either label. [TA2 2613–2614](https://fipat.library.dal.ca/wp-content/uploads/2020/09/FIPAT-TA2-Part-2.pdf) · [Hip flexion analysis](https://pubmed.ncbi.nlm.nih.gov/39021428/)

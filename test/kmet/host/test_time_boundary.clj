(ns kmet.host.test-time-boundary
  "Guard for the duration clock: `System/currentTimeMillis` steps (NTP,
   Android radio time, VM resume), so a duration or deadline measured on it is
   wrong in both directions. Elapsed time in kmet.host.* must come from
   kmet.host.concurrent/monotonic-ms.

   The allowlisted file reads the wall clock for a value compared against
   externally-produced wall-clock data (a lock file's own mtime), not for an
   elapsed duration."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is]]
            [babashka.fs :as fs]))

(def ^:private wall-clock-allowed
  #{"src/kmet/host/fs.clj"})

(def ^:private library-source-root
  "src/kmet/host")

(defn- lib-files []
  (letfn [(walk [dir]
            (mapcat (fn [f] (if (fs/directory? f) (walk f) [f]))
                    (fs/list-dir dir)))]
    (->> (walk library-source-root)
         (map #(str/replace (str %) "\\" "/"))
         (filter #(re-find #"\.clj[ca]?$" %))
         (sort))))

(defn- wall-clock-calls [path]
  (->> (str/split-lines (slurp path))
       (remove #(str/starts-with? (str/trim %) ";"))
       (filter #(re-find #"\(System/currentTimeMillis\)" %))))

(deftest host-measures-durations-monotonically
  (doseq [path (lib-files)]
    (when-not (contains? wall-clock-allowed path)
      (let [calls (wall-clock-calls path)]
        (is (empty? calls)
            (str path " reads the wall clock (" (first calls) ") — durations "
                 "and deadlines must use kmet.host.concurrent/monotonic-ms; "
                 "allowlist an entry only for a value compared against "
                 "externally-produced wall-clock data"))))))

import TechStackSearchBar from "@domains/components/TechStackFilterBox/TechStackSearchBar/TechStackSearchBar";
import type { SectorType } from "@domains/components/ArticleSubmission/types";
import {
  ARTICLE_SECTOR_ENTRY,
  type ArticleSectorKey,
} from "@domains/filter/articleSector";
import { ALL_TOPICS, type AllTopicKey } from "@domains/filter/articleTopic";
import {
  TECH_STACK_ICON_MAP,
  type TechStackKey,
} from "@domains/filter/techStack";
import {
  getTechStackBySector,
  getTopicsBySector,
} from "@domains/utils/sectorHandlers";
import SelectionInputFormField, {
  type EntryTuple,
  type EntryValue,
} from "../SelectionInputFormField/SelectionInputFormField";

const appendKeysOutsideEntries = <K extends string>(
  entries: ReadonlyArray<EntryTuple<K>>,
  keys: K[],
  knownValues: Partial<Record<string, EntryValue>>,
): ReadonlyArray<EntryTuple<K>> => {
  const listedKeys = new Set<string>(entries.map(([key]) => key));
  const unlistedKeys = [...new Set(keys)].filter((key) => !listedKeys.has(key));
  const unlistedEntries = unlistedKeys.map(
    (key): EntryTuple<K> => [key, knownValues[key] ?? { label: key }],
  );
  return [...entries, ...unlistedEntries];
};

interface SectorFormFieldProps {
  sector: SectorType;
  onChange: <K extends keyof SectorType>(
    subField: K,
    subValue: SectorType[K],
  ) => void;
  errors?: {
    sectorValue?: string;
    techStacks?: string;
    topics?: string;
  };
  readOnly?: boolean;
}

function SectorFormField({
  sector,
  onChange,
  errors,
  readOnly,
}: SectorFormFieldProps) {
  const sectorEntriesWithoutAll = ARTICLE_SECTOR_ENTRY.filter(
    ([key]) => key !== "all",
  );

  const techStackEntry = appendKeysOutsideEntries<TechStackKey>(
    getTechStackBySector(sector.value),
    [...(sector.suggestedTechStacks ?? []), ...sector.techStacks],
    TECH_STACK_ICON_MAP,
  );
  const topicEntry = appendKeysOutsideEntries<AllTopicKey>(
    getTopicsBySector(sector.value),
    [...(sector.suggestedTopics ?? []), ...sector.topics],
    ALL_TOPICS,
  );

  const isSectorAll = sector.value === "all";
  const isNonTech = sector.value === "nonTech";

  const handleSectorValueChange = (next: ArticleSectorKey) => {
    onChange("value", next);
    onChange("techStacks", next === "nonTech" ? [] : sector.techStacks);
    onChange("topics", [] as AllTopicKey[]);
    onChange("suggestedTopics", [] as AllTopicKey[]);
  };

  return (
    <>
      <SelectionInputFormField
        entries={sectorEntriesWithoutAll}
        title="직군 선택"
        name="sector"
        type="radio"
        value={sector.value}
        onChange={(next) => handleSectorValueChange(next as ArticleSectorKey)}
        errorMessage={errors?.sectorValue}
        readOnly={readOnly}
      />
      {!(isSectorAll || isNonTech) && (
        <SelectionInputFormField
          entries={techStackEntry}
          title="기술스택"
          name="techStacks"
          type="checkbox"
          value={sector.techStacks}
          onChange={(next) => onChange("techStacks", next as TechStackKey[])}
          errorMessage={errors?.techStacks}
        >
          <TechStackSearchBar
            mode="controlled"
            selectedTechStacks={sector.techStacks}
            onTechStackChange={(techStack) =>
              onChange("techStacks", [...sector.techStacks, techStack])
            }
            closeOnSelect
          />
        </SelectionInputFormField>
      )}
      {!isSectorAll && (
        <SelectionInputFormField
          entries={topicEntry}
          title="주제"
          name="topics"
          type="checkbox"
          value={sector.topics}
          onChange={(next) => onChange("topics", next as AllTopicKey[])}
          errorMessage={errors?.topics}
        />
      )}
    </>
  );
}

export default SectorFormField;
